package com.example.ghuploader

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GitHubException(message: String, val code: Int = 0) : Exception(message)

data class Repo(val name: String, val fullName: String, val branch: String, val isPrivate: Boolean)
data class Head(val commitSha: String, val treeSha: String)
data class TreeEntry(val path: String, val sha: String?)

class GitHubClient(private val token: String) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()
    private val json = "application/json; charset=utf-8".toMediaType()

    private suspend fun raw(method: String, path: String, body: JSONObject? = null): Pair<Int, String> =
        withContext(Dispatchers.IO) {
            var attempt = 0
            while (true) {
                attempt++
                val rb = when {
                    body != null -> body.toString().toRequestBody(json)
                    method == "GET" || method == "DELETE" -> null
                    else -> "{}".toRequestBody(json)
                }
                val req = Request.Builder()
                    .url("https://api.github.com$path")
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/vnd.github+json")
                    .header("X-GitHub-Api-Version", "2022-11-28")
                    .method(method, rb)
                    .build()
                try {
                    http.newCall(req).execute().use { r ->
                        val text = r.body?.string().orEmpty()
                        val retry = r.code == 429 || r.code in 502..504 ||
                            (r.code == 403 && text.contains("rate limit", true))
                        if (!retry || attempt >= 4) return@withContext r.code to text
                    }
                } catch (e: IOException) {
                    if (attempt >= 4) throw GitHubException("নেটওয়ার্ক সমস্যা: ${e.message}")
                }
                delay(2000L * attempt)
            }
            throw IllegalStateException()
        }

    private fun err(code: Int, text: String, what: String = ""): GitHubException {
        val msg = runCatching { JSONObject(text).optString("message") }.getOrDefault("")
        val where = if (what.isNotEmpty()) " [$what]" else ""
        return GitHubException("GitHub $code: ${msg.ifBlank { text.take(200) }}$where", code)
    }

    private suspend fun call(method: String, path: String, body: JSONObject? = null): String {
        val (code, text) = raw(method, path, body)
        if (code in 200..299) return text
        throw err(code, text, "$method ${path.substringBefore('?')}")
    }

    suspend fun login(): String = JSONObject(call("GET", "/user")).getString("login")

    private fun parseRepo(o: JSONObject) = Repo(
        o.getString("name"), o.getString("full_name"),
        o.optString("default_branch", "main"), o.optBoolean("private")
    )

    suspend fun repos(): List<Repo> {
        val arr = JSONArray(call("GET", "/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator"))
        return (0 until arr.length()).map { parseRepo(arr.getJSONObject(it)) }
    }

    suspend fun createRepo(name: String, priv: Boolean): Repo {
        val body = JSONObject().put("name", name).put("private", priv).put("auto_init", true)
        return parseRepo(JSONObject(call("POST", "/user/repos", body)))
    }

    suspend fun deleteRepo(r: Repo) { call("DELETE", "/repos/${r.fullName}") }

    /** null = রিপো খালি (কোনো commit নেই) */
    suspend fun head(r: Repo): Head? {
        val (code, text) = raw("GET", "/repos/${r.fullName}/git/ref/heads/${r.branch}")
        if (code == 404 || code == 409) return null
        if (code !in 200..299) throw err(code, text, "GET ref")
        val commit = JSONObject(text).getJSONObject("object").getString("sha")
        val c = JSONObject(call("GET", "/repos/${r.fullName}/git/commits/$commit"))
        return Head(commit, c.getJSONObject("tree").getString("sha"))
    }

    suspend fun initEmpty(r: Repo) {
        val body = JSONObject()
            .put("message", "Initial commit")
            .put("content", Base64.encodeToString("\n".toByteArray(), Base64.NO_WRAP))
        call("PUT", "/repos/${r.fullName}/contents/.gitkeep", body)
    }

    suspend fun createBlob(r: Repo, data: ByteArray): String {
        val body = JSONObject()
            .put("content", Base64.encodeToString(data, Base64.NO_WRAP))
            .put("encoding", "base64")
        return JSONObject(call("POST", "/repos/${r.fullName}/git/blobs", body)).getString("sha")
    }

    suspend fun listFiles(r: Repo, treeSha: String): List<String> {
        val t = JSONObject(call("GET", "/repos/${r.fullName}/git/trees/$treeSha?recursive=1"))
        val arr = t.getJSONArray("tree")
        return (0 until arr.length()).map { arr.getJSONObject(it) }
            .filter { it.getString("type") == "blob" }
            .map { it.getString("path") }
    }

    /** baseTree == null হলে পুরোনো সব ফাইল বাদ (replace)। sha == null মানে ফাইল ডিলিট। */
    suspend fun commit(r: Repo, head: Head, baseTree: String?, entries: List<TreeEntry>, message: String) {
        val arr = JSONArray()
        entries.forEach {
            arr.put(
                JSONObject().put("path", it.path).put("mode", "100644").put("type", "blob")
                    .put("sha", it.sha ?: JSONObject.NULL)
            )
        }
        val treeBody = JSONObject().put("tree", arr)
        if (baseTree != null) treeBody.put("base_tree", baseTree)
        val tree = JSONObject(call("POST", "/repos/${r.fullName}/git/trees", treeBody)).getString("sha")

        val commitBody = JSONObject().put("message", message).put("tree", tree)
            .put("parents", JSONArray().put(head.commitSha))
        val commit = JSONObject(call("POST", "/repos/${r.fullName}/git/commits", commitBody)).getString("sha")

        call("PATCH", "/repos/${r.fullName}/git/refs/heads/${r.branch}", JSONObject().put("sha", commit))
    }
}
