package com.example.ghuploader

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger

class MainActivity : Activity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: SharedPreferences
    private var client: GitHubClient? = null
    private var repos: List<Repo> = emptyList()
    private var files: List<LocalFile> = emptyList()
    private var busy = false
    private val logs = mutableListOf<String>()

    private lateinit var loginBox: LinearLayout
    private lateinit var homeBox: LinearLayout
    private lateinit var tokenInput: EditText
    private lateinit var userText: TextView
    private lateinit var spinner: Spinner
    private lateinit var sourceText: TextView
    private lateinit var messageInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var logText: TextView
    private val actionButtons = mutableListOf<Button>()

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    // ---------------- UI ----------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp() = LinearLayout.LayoutParams(MATCH, WRAP)

    private fun btn(text: String, action: () -> Unit): Button = Button(this).apply {
        this.text = text
        isAllCaps = false
        setOnClickListener { action() }
        actionButtons.add(this)
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP, 1f)) }
    }

    private fun label(t: String, size: Float = 14f) = TextView(this).apply {
        text = t; textSize = size; setPadding(0, dp(8), 0, dp(4))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("gh", Context.MODE_PRIVATE)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        root.addView(label("GitHub Uploader", 22f), lp())

        // লগইন
        loginBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        loginBox.addView(label("GitHub → Settings → Developer settings → Personal access tokens থেকে টোকেন বানান।\nScope: repo (রিপো ডিলিটের জন্য delete_repo-ও দিন)।"), lp())
        tokenInput = EditText(this).apply {
            hint = "Personal Access Token"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setSingleLine()
        }
        loginBox.addView(tokenInput, lp())
        loginBox.addView(btn("লগইন") { signIn() }, lp())

        // হোম
        homeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        userText = label("", 16f)
        homeBox.addView(userText, lp())
        homeBox.addView(label("Repository"), lp())
        spinner = Spinner(this)
        homeBox.addView(spinner, lp())
        homeBox.addView(row(
            btn("+ নতুন রিপো") { showCreateDialog() },
            btn("রিফ্রেশ") { refreshRepos() },
            btn("লগআউট") { signOut() }
        ), lp())

        homeBox.addView(label("প্রজেক্ট ফাইল", 16f), lp())
        homeBox.addView(row(
            btn("ZIP বাছাই") { pickZipFile() },
            btn("ফোল্ডার বাছাই") { pickFolderDir() }
        ), lp())
        sourceText = label("কিছু বাছাই করা হয়নি")
        homeBox.addView(sourceText, lp())

        messageInput = EditText(this).apply {
            hint = "Commit message"
            setText("Upload via GitHub Uploader")
        }
        homeBox.addView(messageInput, lp())

        homeBox.addView(btn("⬆️ আপলোড (যোগ/আপডেট)") { upload(false) }, lp())
        homeBox.addView(btn("🔄 রিপ্লেস (সব বদলে দাও)") {
            confirm("পুরো প্রজেক্ট রিপ্লেস?", "রিপোর সব পুরোনো ফাইল মুছে শুধু নতুন ফাইলগুলো থাকবে।") { upload(true) }
        }, lp())
        homeBox.addView(btn("🗑️ সব ফাইল ডিলিট") {
            confirm("সব ফাইল ডিলিট?", "রিপোর সব ফাইল মুছে যাবে (Git history-তে থাকবে)।") { deleteAllFiles() }
        }, lp())
        homeBox.addView(btn("❌ পুরো রিপো ডিলিট") { showDeleteRepoDialog() }, lp())

        root.addView(loginBox, lp())
        root.addView(homeBox, lp())

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = View.GONE
        }
        root.addView(progressBar, lp())
        logText = TextView(this).apply { textSize = 12f; setTextIsSelectable(true); setPadding(0, dp(12), 0, 0) }
        root.addView(logText, lp())

        setContentView(ScrollView(this).apply { addView(root) })

        val saved = prefs.getString("token", null)
        if (saved != null) {
            showHome()
            task { connect(saved) }
        } else showLogin()
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    private fun showLogin() { loginBox.visibility = View.VISIBLE; homeBox.visibility = View.GONE }
    private fun showHome() { loginBox.visibility = View.GONE; homeBox.visibility = View.VISIBLE }

    private fun log(s: String) {
        logs.add(s)
        if (logs.size > 15) logs.removeAt(0)
        logText.text = logs.joinToString("\n")
    }

    private fun setBusy(b: Boolean) {
        busy = b
        actionButtons.forEach { it.isEnabled = !b }
        progressBar.visibility = if (b) View.VISIBLE else View.GONE
        if (b) progressBar.progress = 0
    }

    private fun setProgress(f: Float) = runOnUiThread { progressBar.progress = (f * 100).toInt() }

    private fun task(block: suspend () -> Unit) {
        if (busy) return
        setBusy(true)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("❌ " + (e.message ?: e.toString()))
            } finally {
                setBusy(false)
            }
        }
    }

    private fun confirm(title: String, msg: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setPositiveButton("হ্যাঁ") { _, _ -> action() }
            .setNegativeButton("বাতিল", null).show()
    }

    private fun showCreateDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(this).apply { hint = "রিপোর নাম"; setSingleLine() }
        val priv = CheckBox(this).apply { text = "Private"; isChecked = true }
        box.addView(name, lp()); box.addView(priv, lp())
        AlertDialog.Builder(this).setTitle("নতুন রিপো").setView(box)
            .setPositiveButton("বানাও") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isNotEmpty()) createRepo(n, priv.isChecked)
            }
            .setNegativeButton("বাতিল", null).show()
    }

    private fun showDeleteRepoDialog() {
        val r = repos.getOrNull(spinner.selectedItemPosition)
        if (r == null) { Toast.makeText(this, "আগে রিপো বাছাই করুন", Toast.LENGTH_SHORT).show(); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val typed = EditText(this).apply { hint = r.name; setSingleLine() }
        box.addView(TextView(this).apply { text = "ফেরত আসবে না! নিশ্চিত করতে রিপোর নাম লিখুন:\n${r.name}" }, lp())
        box.addView(typed, lp())
        AlertDialog.Builder(this).setTitle("রিপো ডিলিট").setView(box)
            .setPositiveButton("ডিলিট") { _, _ ->
                if (typed.text.toString().trim() == r.name) deleteRepo()
                else Toast.makeText(this, "নাম মেলেনি, ডিলিট হয়নি", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("বাতিল", null).show()
    }

    // ---------------- ফাইল পিকার ----------------

    private fun pickZipFile() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(i, 1)
    }

    private fun pickFolderDir() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), 2)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            1 -> loadZip(uri)
            2 -> loadFolder(uri)
        }
    }

    private fun loadZip(uri: Uri) = task {
        log("ZIP পড়া হচ্ছে…")
        files = withContext(Dispatchers.IO) { Sources.fromZip(applicationContext, uri) }
        sourceText.text = "ZIP • ${uri.lastPathSegment} — ${files.size}টি ফাইল"
        log("📦 ${files.size}টি ফাইল পাওয়া গেছে")
    }

    private fun loadFolder(uri: Uri) = task {
        log("ফোল্ডার স্ক্যান হচ্ছে…")
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
        files = withContext(Dispatchers.IO) { Sources.fromFolder(applicationContext, uri) }
        sourceText.text = "ফোল্ডার • ${uri.lastPathSegment} — ${files.size}টি ফাইল"
        log("📁 ${files.size}টি ফাইল পাওয়া গেছে")
    }

    // ---------------- GitHub কাজ ----------------

    private fun setRepos(list: List<Repo>, select: String?) {
        repos = list
        val names = list.map { it.fullName + if (it.isPrivate) " 🔒" else "" }
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, names)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinner.adapter = adapter
        val idx = list.indexOfFirst { it.fullName == select }
        if (idx >= 0) spinner.setSelection(idx)
    }

    private fun repo(): Repo = repos.getOrNull(spinner.selectedItemPosition) ?: error("আগে রিপো বাছাই করুন")

    private suspend fun connect(t: String) {
        val c = GitHubClient(t)
        val login = c.login()
        client = c
        userText.text = "👤 $login"
        setRepos(c.repos(), null)
        log("✅ লগইন: $login")
    }

    private fun signIn() = task {
        val t = tokenInput.text.toString().trim()
        if (t.isEmpty()) error("টোকেন দিন")
        connect(t)
        prefs.edit().putString("token", t).apply()
        tokenInput.setText("")
        showHome()
    }

    private fun signOut() {
        if (busy) return
        prefs.edit().remove("token").apply()
        client = null; files = emptyList()
        setRepos(emptyList(), null)
        sourceText.text = "কিছু বাছাই করা হয়নি"
        showLogin()
    }

    private fun refreshRepos() = task {
        val cur = repos.getOrNull(spinner.selectedItemPosition)?.fullName
        setRepos(client!!.repos(), cur)
    }

    private fun createRepo(name: String, priv: Boolean) = task {
        val r = client!!.createRepo(name, priv)
        setRepos(listOf(r) + repos, r.fullName)
        log("✅ নতুন রিপো: ${r.fullName}")
    }

    /** replace=false: নতুন/বদলানো ফাইল যোগ হবে, বাকি থাকবে। replace=true: পুরো প্রজেক্ট বদলে যাবে। */
    private fun upload(replace: Boolean) = task {
        val r = repo()
        val c = client!!
        val list = files.filter {
            val ok = it.size <= Sources.MAX_SIZE
            if (!ok) log("⚠️ বড় ফাইল বাদ: ${it.path}")
            ok
        }
        if (list.isEmpty()) error("আগে ZIP/ফোল্ডার বাছাই করুন")

        log("শুরু: ${r.fullName} (${list.size} ফাইল)")
        var head = c.head(r)
        if (head == null) {
            c.initEmpty(r)
            head = c.head(r) ?: error("খালি রিপো ইনিশিয়ালাইজ করা যায়নি")
        }

        val done = AtomicInteger(0)
        val sem = Semaphore(4)
        val entries = coroutineScope {
            list.map { f ->
                async(Dispatchers.IO) {
                    sem.withPermit {
                        val sha = c.createBlob(r, f.read())
                        setProgress(done.incrementAndGet() / list.size.toFloat() * 0.95f)
                        TreeEntry(f.path, sha)
                    }
                }
            }.awaitAll()
        }
        val msg = messageInput.text.toString().ifBlank { "Update" }
        c.commit(r, head, if (replace) null else head.treeSha, entries, msg)
        setProgress(1f)
        log("✅ ${if (replace) "রিপ্লেস" else "আপলোড"} সম্পন্ন: https://github.com/${r.fullName}")
    }

    private fun deleteAllFiles() = task {
        val r = repo()
        val c = client!!
        val head = c.head(r) ?: error("রিপো আগে থেকেই খালি")
        val paths = c.listFiles(r, head.treeSha)
        if (paths.isEmpty()) { log("কোনো ফাইল নেই"); return@task }
        c.commit(r, head, head.treeSha, paths.map { TreeEntry(it, null) }, "Delete all files")
        log("🗑️ ${paths.size}টি ফাইল ডিলিট হয়েছে")
    }

    private fun deleteRepo() = task {
        val r = repo()
        client!!.deleteRepo(r)
        log("🗑️ রিপো ডিলিট: ${r.fullName}")
        setRepos(repos.filter { it.fullName != r.fullName }, null)
    }
}
