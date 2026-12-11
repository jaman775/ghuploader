package com.gituploader.network

import android.net.Uri
import android.util.Base64
import android.util.Base64OutputStream
import com.gituploader.model.*
import com.gituploader.utils.Redact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApiException(val code: Int, val kind: Kind, message: String) : Exception(message) {
    enum class Kind { AUTH, PERMISSION, NOT_FOUND, RATE_LIMIT, CONFLICT, VALIDATION, NETWORK, SERVER, OTHER }
}

/** Thrown when the *local* source of a file (SAF document / ZIP entry) can't be read. Never retried. */
class SourceReadException(cause: Throwable) : RuntimeException(cause.message, cause)

class RepoPage(val items: List<Repo>, val hasNext: Boolean)
class TreeResult(val entries: List<TreeEntry>, val truncated: Boolean)

/**
 * Minimal GitHub REST client built on HttpURLConnection.
 * - HTTPS only.
 * - Retries 429/500/502/503/504 and primary/secondary rate limits with exponential backoff,
 *   honouring Retry-After and X-RateLimit-Reset.
 * - Never retries auth/permission errors.
 */
class GitHubApi(private val tokenProvider: () -> String?) {

    var onRetry: (String) -> Unit = {}

    class Response(val code: Int, val body: String, private val headers: Map<String, String>) {
        fun header(name: String): String? = headers[name.lowercase()]
    }

    // ---------------------------------------------------------------- transport

    private fun once(
        method: String,
        url: String,
        token: String?,
        accept: String,
        writer: ((OutputStream) -> Unit)?
    ): Response {
        require(url.startsWith("https://")) { "HTTPS only" }
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.instanceFollowRedirects = false
            // HttpURLConnection can't send PATCH; GitHub honours the method-override header on POST.
            if (method == "PATCH") {
                conn.requestMethod = "POST"
                conn.setRequestProperty("X-HTTP-Method-Override", "PATCH")
            } else {
                conn.requestMethod = method
            }
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", accept)
            conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            conn.setRequestProperty("User-Agent", "GitUploader/1.0")
            if (writer != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setChunkedStreamingMode(0)
                conn.outputStream.use { writer(it) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            val headers = HashMap<String, String>()
            for ((k, v) in conn.headerFields) {
                if (k != null) headers[k.lowercase()] = v.firstOrNull() ?: ""
            }
            return Response(code, body, headers)
        } finally {
            conn.disconnect()
        }
    }

    private fun isRateLimited(r: Response): Boolean {
        if (r.code == 429) return true
        if (r.code != 403) return false
        return r.header("x-ratelimit-remaining") == "0" ||
            r.header("retry-after") != null ||
            r.body.contains("rate limit", ignoreCase = true)
    }

    private fun backoff(attempt: Int): Long =
        (1000L shl (attempt - 1).coerceAtMost(4)) + (0..400).random()

    private fun waitMillis(r: Response, attempt: Int): Long {
        r.header("retry-after")?.toLongOrNull()?.let { return it * 1000 + 500 }
        if (isRateLimited(r) && r.header("x-ratelimit-remaining") == "0") {
            r.header("x-ratelimit-reset")?.toLongOrNull()?.let {
                return (it * 1000 - System.currentTimeMillis()).coerceAtLeast(1000) + 1000
            }
        }
        return backoff(attempt)
    }

    private suspend fun send(
        method: String,
        url: String,
        token: String? = tokenProvider(),
        accept: String = JSON,
        writer: ((OutputStream) -> Unit)? = null,
        maxAttempts: Int = 5
    ): Response {
        var attempt = 0
        while (true) {
            attempt++
            val r = try {
                withContext(Dispatchers.IO) { once(method, url, token, accept, writer) }
            } catch (e: IOException) {
                if (attempt >= maxAttempts) {
                    throw ApiException(
                        0, ApiException.Kind.NETWORK,
                        "Network unavailable or timed out. Check your connection and try again."
                    )
                }
                val w = backoff(attempt)
                onRetry("Network error (${e.javaClass.simpleName}); retry $attempt in ${w / 1000}s")
                delay(w)
                continue
            }
            val retryable = r.code in RETRY_CODES || isRateLimited(r)
            if (!retryable || attempt >= maxAttempts) return r
            val w = waitMillis(r, attempt)
            if (w > MAX_WAIT_MS) return r // surface as a rate-limit error instead of freezing the UI
            onRetry("HTTP ${r.code}; retrying in ${w / 1000}s (attempt $attempt/$maxAttempts)")
            delay(w)
        }
    }

    // ---------------------------------------------------------------- errors

    private fun message(r: Response): String = try {
        JSONObject(r.body).optString("message", "")
    } catch (e: Exception) {
        ""
    }

    private fun fail(r: Response): Nothing {
        val msg = Redact.clean(message(r))
        if (isRateLimited(r)) {
            val reset = r.header("x-ratelimit-reset")?.toLongOrNull()
            val at = reset?.let { " Resets at " + SimpleDateFormat("HH:mm", Locale.US).format(Date(it * 1000)) + "." } ?: ""
            throw ApiException(r.code, ApiException.Kind.RATE_LIMIT, "GitHub rate limit exceeded.$at Try again later.")
        }
        when (r.code) {
            401 -> throw ApiException(401, ApiException.Kind.AUTH, "Your token is invalid or has expired. Please sign in again.")
            403 -> throw ApiException(
                403, ApiException.Kind.PERMISSION,
                "Missing permissions" + (if (msg.isNotEmpty()) ": $msg" else "") +
                    ". The token needs the 'repo' (and 'workflow') scope and write access to this repository."
            )
            404 -> throw ApiException(
                404, ApiException.Kind.NOT_FOUND,
                "Not found. The repository, branch or resource doesn't exist, or your token can't access it."
            )
            409 -> throw ApiException(409, ApiException.Kind.CONFLICT, msg.ifEmpty { "Conflict." })
            422 -> throw ApiException(422, ApiException.Kind.VALIDATION, msg.ifEmpty { "GitHub rejected the request." })
            in 500..599 -> throw ApiException(r.code, ApiException.Kind.SERVER, "GitHub is having trouble (HTTP ${r.code}). Try again shortly.")
            else -> throw ApiException(r.code, ApiException.Kind.OTHER, "GitHub returned HTTP ${r.code}" + if (msg.isNotEmpty()) ": $msg" else "")
        }
    }

    private fun ok(r: Response): Response {
        if (r.code in 200..299) return r
        fail(r)
    }

    private fun JSONObject.str(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).ifEmpty { null }

    private fun enc(branch: String) = Uri.encode(branch, "/")
    private fun repoUrl(owner: String, repo: String) = "$BASE/repos/$owner/$repo"

    // ---------------------------------------------------------------- account & repos

    suspend fun getUser(token: String): GhUser {
        val r = ok(send("GET", "$BASE/user", token = token))
        val j = JSONObject(r.body)
        return GhUser(
            login = j.getString("login"),
            name = j.str("name"),
            avatarUrl = j.str("avatar_url"),
            publicRepos = j.optInt("public_repos", 0),
            privateRepos = j.optInt("owned_private_repos", 0),
            scopes = r.header("x-oauth-scopes")
        )
    }

    suspend fun listRepos(page: Int): RepoPage {
        val url = "$BASE/user/repos?per_page=$PAGE_SIZE&page=$page&sort=updated" +
            "&affiliation=owner,collaborator,organization_member"
        val r = ok(send("GET", url))
        val arr = JSONArray(r.body)
        val list = ArrayList<Repo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.getJSONObject(i)
            list += Repo(
                id = j.getLong("id"),
                name = j.getString("name"),
                owner = j.getJSONObject("owner").getString("login"),
                description = j.str("description"),
                isPrivate = j.optBoolean("private", false),
                defaultBranch = j.str("default_branch") ?: "main",
                updatedAt = j.str("pushed_at") ?: j.str("updated_at"),
                canPush = j.optJSONObject("permissions")?.optBoolean("push", true) ?: true
            )
        }
        val hasNext = r.header("link")?.contains("rel=\"next\"") == true
        return RepoPage(list, hasNext)
    }

    suspend fun createRepo(name: String, description: String, isPrivate: Boolean) {
        val body = JSONObject().put("name", name).put("private", isPrivate)
        if (description.isNotBlank()) body.put("description", description)
        val bytes = body.toString().toByteArray()
        val r = send("POST", "$BASE/user/repos", writer = { it.write(bytes) })
        if (r.code == 422) {
            val detail = try {
                JSONObject(r.body).optJSONArray("errors")?.optJSONObject(0)?.optString("message").orEmpty()
            } catch (e: Exception) {
                ""
            }
            val text = if (detail.contains("already exists", true) || message(r).contains("already exists", true))
                "A repository with this name already exists on your account."
            else message(r).ifEmpty { "GitHub rejected the repository name." }
            throw ApiException(422, ApiException.Kind.VALIDATION, text)
        }
        ok(r)
    }

    // ---------------------------------------------------------------- git data

    /** Returns the commit SHA at the branch head, or null if the ref doesn't exist (404) or the repo is empty (409). */
    suspend fun getBranchHead(owner: String, repo: String, branch: String): String? {
        val r = send("GET", "${repoUrl(owner, repo)}/git/ref/heads/${enc(branch)}")
        if (r.code == 404 || r.code == 409) return null
        return JSONObject(ok(r).body).getJSONObject("object").getString("sha")
    }

    /** A repository with no commits answers 409 on the commits endpoint. */
    suspend fun isRepoEmpty(owner: String, repo: String): Boolean {
        val r = send("GET", "${repoUrl(owner, repo)}/commits?per_page=1")
        if (r.code == 409) return true
        ok(r)
        return JSONArray(r.body).length() == 0
    }

    /**
     * The Git Data API refuses every write on a repository that has no commits (HTTP 409), so the very first commit
     * has to be made through the Contents API. It creates an empty .gitkeep on the default branch.
     */
    suspend fun initEmptyRepo(owner: String, repo: String, branch: String): String {
        val body = JSONObject()
            .put("message", "Initialize repository")
            .put("content", "")
            .put("branch", branch)
            .toString().toByteArray()
        val r = ok(send("PUT", "${repoUrl(owner, repo)}/contents/.gitkeep", writer = { it.write(body) }))
        return JSONObject(r.body).getJSONObject("commit").getString("sha")
    }

    suspend fun getCommitTree(owner: String, repo: String, commitSha: String): String {
        val r = ok(send("GET", "${repoUrl(owner, repo)}/git/commits/$commitSha"))
        return JSONObject(r.body).getJSONObject("tree").getString("sha")
    }

    /** Streams [open] through a Base64 encoder straight into the request body, so large files never sit in memory. */
    suspend fun createBlob(owner: String, repo: String, open: () -> InputStream): String {
        val ctx = currentCoroutineContext()
        val r = ok(
            send("POST", "${repoUrl(owner, repo)}/git/blobs", writer = { out ->
                out.write("{\"encoding\":\"base64\",\"content\":\"".toByteArray())
                val guard = object : FilterOutputStream(out) {
                    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)
                    override fun close() = flush()
                }
                val b64 = Base64OutputStream(guard, Base64.NO_WRAP)
                val input = try {
                    open()
                } catch (e: IOException) {
                    throw SourceReadException(e)
                }
                input.use { inp ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val n = try {
                            inp.read(buf)
                        } catch (e: IOException) {
                            throw SourceReadException(e)
                        }
                        if (n < 0) break
                        ctx.ensureActive()
                        b64.write(buf, 0, n)
                    }
                }
                b64.close()
                out.write("\"}".toByteArray())
            })
        )
        return JSONObject(r.body).getString("sha")
    }

    suspend fun createTree(owner: String, repo: String, baseTree: String?, entries: List<TreeEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject()
                    .put("path", e.path)
                    .put("mode", e.mode)
                    .put("type", e.type)
                    .put("sha", e.sha ?: JSONObject.NULL)
            )
        }
        val body = JSONObject().put("tree", arr)
        if (baseTree != null) body.put("base_tree", baseTree)
        val bytes = body.toString().toByteArray()
        val r = ok(send("POST", "${repoUrl(owner, repo)}/git/trees", writer = { it.write(bytes) }))
        return JSONObject(r.body).getString("sha")
    }

    suspend fun getTreeRecursive(owner: String, repo: String, treeSha: String): TreeResult {
        val r = ok(send("GET", "${repoUrl(owner, repo)}/git/trees/$treeSha?recursive=1"))
        val j = JSONObject(r.body)
        val arr = j.getJSONArray("tree")
        val list = ArrayList<TreeEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i)
            list += TreeEntry(t.getString("path"), t.optString("mode"), t.getString("type"), t.optString("sha"))
        }
        return TreeResult(list, j.optBoolean("truncated", false))
    }

    suspend fun createCommit(owner: String, repo: String, message: String, tree: String, parents: List<String>): String {
        val body = JSONObject()
            .put("message", message)
            .put("tree", tree)
            .put("parents", JSONArray(parents))
            .toString().toByteArray()
        val r = ok(send("POST", "${repoUrl(owner, repo)}/git/commits", writer = { it.write(body) }))
        return JSONObject(r.body).getString("sha")
    }

    /** Fast-forward only (force=false). A non-fast-forward is reported, never overridden. */
    suspend fun updateRef(owner: String, repo: String, branch: String, sha: String) {
        val body = JSONObject().put("sha", sha).put("force", false).toString().toByteArray()
        val r = send("PATCH", "${repoUrl(owner, repo)}/git/refs/heads/${enc(branch)}", writer = { it.write(body) })
        if (r.code == 422 || r.code == 409) {
            throw ApiException(
                r.code, ApiException.Kind.CONFLICT,
                "The branch changed on GitHub while uploading (not a fast-forward). Nothing was overwritten. Refresh and try again."
            )
        }
        ok(r)
    }

    // ---------------------------------------------------------------- Actions

    suspend fun listRuns(owner: String, repo: String): List<RunInfo> {
        val r = ok(send("GET", "${repoUrl(owner, repo)}/actions/runs?per_page=30"))
        val arr = JSONObject(r.body).getJSONArray("workflow_runs")
        val out = ArrayList<RunInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.getJSONObject(i)
            val title = j.str("display_title")
                ?: j.optJSONObject("head_commit")?.str("message")?.lineSequence()?.firstOrNull()
                ?: ""
            out += RunInfo(
                id = j.getLong("id"),
                name = j.str("name") ?: "Workflow",
                runNumber = j.optInt("run_number"),
                branch = j.str("head_branch") ?: "",
                title = title,
                event = j.str("event") ?: "",
                status = j.str("status") ?: "",
                conclusion = j.str("conclusion"),
                startedAt = j.str("run_started_at") ?: j.str("created_at"),
                updatedAt = j.str("updated_at"),
                htmlUrl = j.str("html_url")
            )
        }
        return out
    }

    suspend fun listJobs(owner: String, repo: String, runId: Long): List<JobInfo> {
        val r = ok(send("GET", "${repoUrl(owner, repo)}/actions/runs/$runId/jobs?per_page=50"))
        val arr = JSONObject(r.body).getJSONArray("jobs")
        val out = ArrayList<JobInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.getJSONObject(i)
            val steps = ArrayList<StepInfo>()
            val sa = j.optJSONArray("steps")
            if (sa != null) for (k in 0 until sa.length()) {
                val s = sa.getJSONObject(k)
                steps += StepInfo(s.optInt("number"), s.optString("name"), s.optString("status"), s.str("conclusion"))
            }
            out += JobInfo(
                id = j.getLong("id"),
                name = j.optString("name"),
                status = j.optString("status"),
                conclusion = j.str("conclusion"),
                startedAt = j.str("started_at"),
                completedAt = j.str("completed_at"),
                steps = steps
            )
        }
        return out
    }

    suspend fun listArtifacts(owner: String, repo: String, runId: Long): List<ArtifactInfo> {
        val r = ok(send("GET", "${repoUrl(owner, repo)}/actions/runs/$runId/artifacts"))
        val arr = JSONObject(r.body).getJSONArray("artifacts")
        val out = ArrayList<ArtifactInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val j = arr.getJSONObject(i)
            out += ArtifactInfo(
                id = j.getLong("id"),
                name = j.optString("name"),
                sizeBytes = j.optLong("size_in_bytes"),
                expired = j.optBoolean("expired", false),
                expiresAt = j.str("expires_at")
            )
        }
        return out
    }

    /** Job logs: GitHub answers 302 to a short-lived signed URL. The token is NOT sent to that host. Returns the tail of the log. */
    suspend fun jobLogTail(owner: String, repo: String, jobId: Long, maxChars: Int = 200_000): String {
        val sb = StringBuilder()
        followToSigned("${repoUrl(owner, repo)}/actions/jobs/$jobId/logs") { input, _ ->
            val reader = input.bufferedReader(Charsets.UTF_8)
            val buf = CharArray(16 * 1024)
            while (true) {
                val n = reader.read(buf)
                if (n < 0) break
                sb.append(buf, 0, n)
                if (sb.length > maxChars * 2) sb.delete(0, sb.length - maxChars)
            }
        }
        return if (sb.length > maxChars) sb.substring(sb.length - maxChars) else sb.toString()
    }

    suspend fun downloadArtifact(owner: String, repo: String, artifactId: Long, sink: (InputStream, Long) -> Unit) {
        followToSigned("${repoUrl(owner, repo)}/actions/artifacts/$artifactId/zip", sink)
    }

    private fun trustedRedirectHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "github.com" || h.endsWith(".github.com") ||
            h.endsWith(".githubusercontent.com") || h == "githubusercontent.com" ||
            h.endsWith(".blob.core.windows.net")
    }

    private suspend fun followToSigned(apiUrl: String, consume: (InputStream, Long) -> Unit) {
        val first = send("GET", apiUrl, accept = "application/vnd.github+json")
        if (first.code !in intArrayOf(301, 302, 303, 307, 308)) {
            if (first.code in 200..299) throw ApiException(first.code, ApiException.Kind.OTHER, "Unexpected response from GitHub.")
            if (first.code == 410) throw ApiException(410, ApiException.Kind.NOT_FOUND, "This artifact or log has expired and is no longer available.")
            fail(first)
        }
        var next = first.header("location") ?: throw ApiException(0, ApiException.Kind.OTHER, "GitHub gave no download location.")
        withContext(Dispatchers.IO) {
            var hops = 0
            while (true) {
                val u = URL(next)
                if (u.protocol != "https" || !trustedRedirectHost(u.host)) {
                    throw ApiException(0, ApiException.Kind.OTHER, "Refusing to download from an untrusted host.")
                }
                val conn = u.openConnection() as HttpURLConnection
                try {
                    conn.connectTimeout = 15_000
                    conn.readTimeout = 60_000
                    conn.instanceFollowRedirects = false
                    conn.setRequestProperty("User-Agent", "GitUploader/1.0")
                    // Deliberately no Authorization header: the signed URL carries its own credentials.
                    val code = conn.responseCode
                    when {
                        code in 200..299 -> {
                            consume(conn.inputStream, conn.contentLengthLong)
                            return@withContext
                        }
                        code in intArrayOf(301, 302, 303, 307, 308) && hops++ < 3 ->
                            next = conn.getHeaderField("Location")
                                ?: throw ApiException(code, ApiException.Kind.OTHER, "Bad redirect from download host.")
                        code == 403 || code == 404 || code == 410 ->
                            throw ApiException(code, ApiException.Kind.NOT_FOUND, "The download link has expired. Refresh and try again.")
                        else -> throw ApiException(code, ApiException.Kind.OTHER, "Download failed (HTTP $code).")
                    }
                } finally {
                    conn.disconnect()
                }
            }
        }
    }

    private companion object {
        const val BASE = "https://api.github.com"
        const val JSON = "application/vnd.github+json"
        const val PAGE_SIZE = 30
        const val MAX_WAIT_MS = 60_000L
        val RETRY_CODES = setOf(429, 500, 502, 503, 504)
    }
}
