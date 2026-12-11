package com.gituploader.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k)
private inline fun <T> JSONArray.mapObjects(f: (JSONObject) -> T): List<T> = List(length()) { f(getJSONObject(it)) }
private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
private fun encPath(p: String) = p.split("/").joinToString("/") { enc(it) }

class GitHubApi(private val tokenProvider: () -> String?) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(120, TimeUnit.SECONDS).build()
    private val json = "application/json; charset=utf-8".toMediaType()

    private suspend fun call(method: String, path: String, body: JSONObject? = null, token: String? = null): String =
        withContext(Dispatchers.IO) {
            val t = token ?: tokenProvider() ?: throw GitHubException("You are not signed in.", 401)
            val rb = if (method == "GET") null else (body?.toString() ?: "{}").toRequestBody(json)
            val req = Request.Builder().url("https://api.github.com$path")
                .header("Authorization", "Bearer $t")
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .method(method, rb).build()
            client.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (!r.isSuccessful) {
                    val j = runCatching { JSONObject(text) }.getOrNull()
                    val detail = j?.optJSONArray("errors")?.let { a ->
                        (0 until a.length()).mapNotNull { i ->
                            val e = a.opt(i); if (e is JSONObject) e.optString("message").ifBlank { null } else e?.toString()
                        }.firstOrNull()
                    }
                    val msg = (j?.optString("message").orEmpty()).let { m -> if (detail != null) "$m: $detail" else m }
                    throw GitHubException(
                        when (r.code) {
                            401 -> "Token is invalid or expired. Create a new token and sign in again."
                            403 -> msg.ifBlank { "Access denied. Check the token's permissions or the rate limit." }
                            404 -> "Not found. Check the name and that the token has the right permissions."
                            else -> msg.ifBlank { "GitHub returned error ${r.code}." }
                        }, r.code,
                    )
                }
                text
            }
        }

    private suspend fun obj(path: String, token: String? = null) = JSONObject(call("GET", path, token = token))
    private suspend fun arr(path: String) = JSONArray(call("GET", path))

    // ---- account ----
    private fun parseUser(o: JSONObject) = User(
        o.getString("login"), o.str("name"), o.str("bio"), o.optInt("public_repos"), o.optInt("followers"),
    )
    suspend fun validate(token: String) = parseUser(obj("/user", token))
    suspend fun me() = parseUser(obj("/user"))

    suspend fun repos(): List<Repo> {
        val out = mutableListOf<Repo>()
        for (page in 1..5) {
            val a = arr("/user/repos?per_page=100&sort=updated&page=$page&affiliation=owner,collaborator,organization_member")
            out += a.mapObjects {
                Repo(it.getString("name"), it.getJSONObject("owner").getString("login"), it.str("description"),
                    it.optBoolean("private"), it.optString("default_branch", "main"), it.optInt("stargazers_count"),
                    it.str("language"), it.optString("updated_at").take(10))
            }
            if (a.length() < 100) break
        }
        return out
    }

    // ---- repository lists ----
    suspend fun branches(o: String, r: String) = arr("/repos/$o/$r/branches?per_page=100").mapObjects {
        FeedItem(it.getString("name"), badge = if (it.optBoolean("protected")) "protected" else null)
    }
    suspend fun commits(o: String, r: String) = arr("/repos/$o/$r/commits?per_page=30").mapObjects {
        val c = it.getJSONObject("commit")
        FeedItem(c.getString("message").lineSequence().first(),
            "${c.getJSONObject("author").optString("name")} · ${it.getString("sha").take(7)} · ${c.getJSONObject("author").optString("date").take(10)}",
            url = it.optString("html_url"))
    }
    suspend fun issues(o: String, r: String) = arr("/repos/$o/$r/issues?state=all&per_page=40")
        .let { a -> List(a.length()) { a.getJSONObject(it) } }.filter { !it.has("pull_request") }.map {
            FeedItem("#${it.getInt("number")} ${it.getString("title")}",
                "by ${it.getJSONObject("user").getString("login")} · ${it.optString("created_at").take(10)}",
                it.optString("state"), it.optString("html_url"))
        }
    suspend fun pulls(o: String, r: String) = arr("/repos/$o/$r/pulls?state=all&per_page=30").mapObjects {
        FeedItem("#${it.getInt("number")} ${it.getString("title")}",
            "${it.getJSONObject("head").optString("ref")} → ${it.getJSONObject("base").optString("ref")}",
            if (!it.isNull("merged_at")) "merged" else it.optString("state"), it.optString("html_url"))
    }
    suspend fun runs(o: String, r: String) =
        obj("/repos/$o/$r/actions/runs?per_page=20").getJSONArray("workflow_runs").mapObjects {
            FeedItem(it.str("display_title") ?: it.optString("name"),
                "${it.optString("name")} · ${it.optString("head_branch")} · ${it.optString("created_at").take(10)}",
                it.str("conclusion") ?: it.optString("status"), it.optString("html_url"))
        }
    suspend fun releases(o: String, r: String) = arr("/repos/$o/$r/releases?per_page=20").mapObjects {
        FeedItem(it.str("name")?.ifBlank { null } ?: it.getString("tag_name"),
            "${it.getString("tag_name")} · ${it.optString("published_at").take(10)}",
            if (it.optBoolean("prerelease")) "prerelease" else if (it.optBoolean("draft")) "draft" else null,
            it.optString("html_url"))
    }

    // ---- account feeds ----
    suspend fun events(login: String) = arr("/users/$login/events?per_page=30").mapObjects {
        val kind = when (val t = it.optString("type")) {
            "PushEvent" -> "Pushed"; "CreateEvent" -> "Created"; "WatchEvent" -> "Starred"
            "ForkEvent" -> "Forked"; "IssuesEvent" -> "Issue activity"; "PullRequestEvent" -> "Pull request activity"
            "DeleteEvent" -> "Deleted"; else -> t.removeSuffix("Event")
        }
        FeedItem(kind, "${it.getJSONObject("repo").optString("name")} · ${it.optString("created_at").take(10)}")
    }
    suspend fun orgs() = arr("/user/orgs").mapObjects { FeedItem(it.getString("login"), it.str("description") ?: "") }
    suspend fun notifications() = arr("/notifications?per_page=30").mapObjects {
        FeedItem(it.getJSONObject("subject").getString("title"),
            it.getJSONObject("repository").getString("full_name"), it.optString("reason").replace('_', ' '))
    }

    // ---- uploading ----
    suspend fun branchSha(o: String, r: String, branch: String): String =
        obj("/repos/$o/$r/git/ref/heads/$branch").getJSONObject("object").getString("sha")

    suspend fun createBranch(o: String, r: String, name: String, fromSha: String) {
        call("POST", "/repos/$o/$r/git/refs", JSONObject().put("ref", "refs/heads/$name").put("sha", fromSha))
    }

    suspend fun putFile(o: String, r: String, branch: String, path: String, bytes: ByteArray, message: String) {
        val p = encPath(path)
        val sha = try {
            val t = call("GET", "/repos/$o/$r/contents/$p?ref=${enc(branch)}")
            if (t.trimStart().startsWith("{")) JSONObject(t).str("sha") else null
        } catch (e: GitHubException) { if (e.code == 404) null else throw e }
        val body = JSONObject().put("message", message).put("branch", branch)
            .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
        if (sha != null) body.put("sha", sha)
        call("PUT", "/repos/$o/$r/contents/$p", body)
    }

    /** Uploads raw bytes as a Git blob (no commit yet). Returns the blob SHA. */
    suspend fun createBlob(o: String, r: String, bytes: ByteArray): String =
        JSONObject(call("POST", "/repos/$o/$r/git/blobs",
            JSONObject().put("content", Base64.encodeToString(bytes, Base64.NO_WRAP)).put("encoding", "base64")))
            .getString("sha")

    /** Adds all [files] (path to blob SHA) to [branch] in ONE commit. */
    suspend fun commitFiles(o: String, r: String, branch: String, message: String, files: List<Pair<String, String>>): String {
        val head = branchSha(o, r, branch)
        var tree = obj("/repos/$o/$r/git/commits/$head").getJSONObject("tree").getString("sha")
        for (chunk in files.chunked(500)) {
            val entries = JSONArray()
            chunk.forEach { (path, sha) ->
                entries.put(JSONObject().put("path", path).put("mode", "100644").put("type", "blob").put("sha", sha))
            }
            tree = JSONObject(call("POST", "/repos/$o/$r/git/trees",
                JSONObject().put("base_tree", tree).put("tree", entries))).getString("sha")
        }
        val commit = JSONObject(call("POST", "/repos/$o/$r/git/commits",
            JSONObject().put("message", message).put("tree", tree).put("parents", JSONArray().put(head)))).getString("sha")
        call("PATCH", "/repos/$o/$r/git/refs/heads/$branch", JSONObject().put("sha", commit))
        return commit
    }

    suspend fun createPullRequest(
        o: String, r: String, title: String, head: String, base: String, body: String = "", draft: Boolean = false,
    ): String = JSONObject(call("POST", "/repos/$o/$r/pulls",
        JSONObject().put("title", title).put("head", head).put("base", base).put("body", body).put("draft", draft)))
        .getString("html_url")

    suspend fun createIssue(o: String, r: String, title: String, body: String): String =
        JSONObject(call("POST", "/repos/$o/$r/issues", JSONObject().put("title", title).put("body", body)))
            .getString("html_url")

    suspend fun createRelease(
        o: String, r: String, tag: String, name: String, body: String, target: String,
        prerelease: Boolean, draft: Boolean, generateNotes: Boolean,
    ): String = JSONObject(call("POST", "/repos/$o/$r/releases",
        JSONObject().put("tag_name", tag).put("target_commitish", target).put("name", name.ifBlank { tag })
            .put("body", body).put("prerelease", prerelease).put("draft", draft)
            .put("generate_release_notes", generateNotes))).getString("html_url")
}
