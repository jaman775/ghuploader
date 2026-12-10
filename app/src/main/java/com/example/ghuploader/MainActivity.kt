package com.example.ghuploader

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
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

    // ---------- রং ----------
    private val cBg = Color.parseColor("#F1F4F8")
    private val cHeader = Color.parseColor("#0F1B2D")
    private val cInk = Color.parseColor("#17212F")
    private val cMuted = Color.parseColor("#667085")
    private val cLine = Color.parseColor("#DFE5EE")
    private val cField = Color.parseColor("#F8FAFC")
    private val cPrimary = Color.parseColor("#0B7A6B")
    private val cDanger = Color.parseColor("#B42318")
    private val cDangerLine = Color.parseColor("#F2B8B0")
    private val cLogBg = Color.parseColor("#0C1524")

    private val logInfo = Color.parseColor("#C5D0DF")
    private val logOk = Color.parseColor("#5EE0B0")
    private val logErr = Color.parseColor("#FF9E94")
    private val logWarn = Color.parseColor("#FFCF70")

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private enum class Kind { PRIMARY, SECONDARY, DANGER, TEXT }

    // ---------- অবস্থা ----------
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: SharedPreferences
    private var client: GitHubClient? = null
    private var repos: List<Repo> = emptyList()
    private var selectedIdx = 0
    private var files: List<LocalFile> = emptyList()
    private var busy = false
    private val logs = mutableListOf<Pair<String, Int>>()

    // ---------- ভিউ ----------
    private lateinit var userChip: LinearLayout
    private lateinit var avatar: TextView
    private lateinit var userName: TextView
    private lateinit var loginCard: LinearLayout
    private lateinit var homeBox: LinearLayout
    private lateinit var tokenInput: EditText
    private lateinit var repoName: TextView
    private lateinit var repoMeta: TextView
    private lateinit var zoneCount: TextView
    private lateinit var zoneLabel: TextView
    private lateinit var zoneSub: TextView
    private lateinit var messageInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var logCard: LinearLayout
    private lateinit var logText: TextView
    private val actionViews = mutableListOf<View>()

    // ---------- ডিজাইন সহায়ক ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(
        fill: Int, radius: Int, stroke: Int = Color.TRANSPARENT,
        strokeDp: Int = 0, dashed: Boolean = false
    ) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (strokeDp > 0) {
            if (dashed) setStroke(dp(strokeDp), stroke, dp(7).toFloat(), dp(5).toFloat())
            else setStroke(dp(strokeDp), stroke)
        }
    }

    private fun ripple(bg: Drawable): Drawable =
        RippleDrawable(ColorStateList.valueOf(0x22000000), bg, null)

    private fun medium() = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private fun lp(top: Int = 0, bottom: Int = 0) =
        LinearLayout.LayoutParams(MATCH, WRAP).apply { topMargin = dp(top); bottomMargin = dp(bottom) }

    private fun half(start: Int, end: Int) =
        LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(start); marginEnd = dp(end) }

    private fun text(t: String, size: Float, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = t; textSize = size; setTextColor(color)
        if (bold) typeface = medium()
    }

    private fun note(t: String) = text(t, 12.5f, cMuted).apply { setLineSpacing(0f, 1.15f) }

    private fun card(borderColor: Int = cLine) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(16), dp(16), dp(16))
        background = shape(Color.WHITE, 16, borderColor, 1)
    }

    private fun field(hint: String, pwd: Boolean = false) = EditText(this).apply {
        this.hint = hint
        textSize = 15f
        setTextColor(cInk)
        setHintTextColor(Color.parseColor("#98A2B3"))
        inputType = if (pwd) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT
        setSingleLine()
        background = shape(cField, 12, cLine, 1)
        setPadding(dp(14), dp(13), dp(14), dp(13))
    }

    private fun action(label: String, kind: Kind, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        textSize = 15f
        typeface = medium()
        minHeight = dp(50)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        when (kind) {
            Kind.PRIMARY -> { setTextColor(Color.WHITE); background = ripple(shape(cPrimary, 12)) }
            Kind.SECONDARY -> { setTextColor(cInk); background = ripple(shape(Color.WHITE, 12, Color.parseColor("#C9D1DD"), 1)) }
            Kind.DANGER -> { setTextColor(cDanger); background = ripple(shape(Color.WHITE, 12, cDangerLine, 1)) }
            Kind.TEXT -> { setTextColor(cPrimary); minHeight = dp(42); background = ripple(shape(Color.TRANSPARENT, 10)) }
        }
        isClickable = true
        setOnClickListener { onClick() }
        actionViews.add(this)
    }

    // ---------- স্ক্রিন তৈরি ----------
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("gh", Context.MODE_PRIVATE)

        window.statusBarColor = cHeader
        window.decorView.systemUiVisibility = 0

        val outer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(cBg) }

        // হেডার
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(cHeader)
            setPadding(dp(18), dp(12), dp(10), dp(12))
        }
        header.addView(text("GitHub Uploader", 19f, Color.WHITE, true), LinearLayout.LayoutParams(0, WRAP, 1f))

        userChip = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        avatar = text("?", 14f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(cPrimary) }
        }
        userChip.addView(avatar, LinearLayout.LayoutParams(dp(32), dp(32)))
        userName = text("", 13f, Color.parseColor("#D7DFEA")).apply {
            maxWidth = dp(110); maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(4), 0)
        }
        userChip.addView(userName, LinearLayout.LayoutParams(WRAP, WRAP))
        val logout = text("বের হন", 13f, Color.parseColor("#8FA3BC")).apply {
            setPadding(dp(10), dp(10), dp(10), dp(10)); isClickable = true
            background = ripple(shape(Color.TRANSPARENT, 10))
            setOnClickListener { signOut() }
        }
        userChip.addView(logout, LinearLayout.LayoutParams(WRAP, WRAP))
        header.addView(userChip, LinearLayout.LayoutParams(WRAP, WRAP))
        outer.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        // পাতলা প্রগ্রেস বার
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100; visibility = View.INVISIBLE
            progressTintList = ColorStateList.valueOf(cPrimary)
            indeterminateTintList = ColorStateList.valueOf(cPrimary)
            progressBackgroundTintList = ColorStateList.valueOf(cLine)
        }
        outer.addView(progressBar, LinearLayout.LayoutParams(MATCH, dp(4)))

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }

        // ----- লগইন কার্ড -----
        loginCard = card()
        loginCard.addView(text("লগইন করুন", 20f, cInk, true), lp())
        loginCard.addView(note("GitHub অ্যাকাউন্টের Personal Access Token দিন। টোকেন শুধু এই ফোনেই থাকবে।"), lp(4, 14))
        tokenInput = field("ghp_… টোকেন", pwd = true)
        loginCard.addView(tokenInput, lp(0, 12))
        loginCard.addView(
            note("টোকেন বানাতে: GitHub → Settings → Developer settings → Personal access tokens (classic)।\nপ্রয়োজনীয় অনুমতি: repo এবং delete_repo।"),
            lp(0, 14)
        )
        loginCard.addView(action("লগইন", Kind.PRIMARY) { signIn() }, lp())
        content.addView(loginCard, lp(0, 12))

        // ----- হোম -----
        homeBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // রিপোজিটরি
        val repoCard = card()
        repoCard.addView(text("রিপোজিটরি", 16f, cInk, true), lp(0, 10))
        val selector = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = ripple(shape(cField, 12, cLine, 1))
            isClickable = true
            setOnClickListener { showRepoPicker() }
        }
        val selText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        repoName = text("", 15.5f, cInk, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        repoMeta = text("", 12.5f, cMuted)
        selText.addView(repoName, lp()); selText.addView(repoMeta, lp(2))
        selector.addView(selText, LinearLayout.LayoutParams(0, WRAP, 1f))
        selector.addView(text("▾", 18f, cMuted), LinearLayout.LayoutParams(WRAP, WRAP))
        repoCard.addView(selector, lp(0, 6))
        val repoRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        repoRow.addView(action("+ নতুন রিপো", Kind.TEXT) { showCreateDialog() }, half(0, 4))
        repoRow.addView(action("রিফ্রেশ", Kind.TEXT) { refreshRepos() }, half(4, 0))
        repoCard.addView(repoRow, lp())
        homeBox.addView(repoCard, lp(0, 12))

        // প্রজেক্ট ফাইল
        val srcCard = card()
        srcCard.addView(text("প্রজেক্ট ফাইল", 16f, cInk, true), lp(0, 10))
        val zone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(22), dp(16), dp(22))
            background = shape(cField, 14, Color.parseColor("#B8C2D1"), 1, dashed = true)
        }
        zoneCount = text("—", 34f, cInk, true).apply { gravity = Gravity.CENTER }
        zoneLabel = text("কিছু বাছাই করা হয়নি", 14.5f, cInk, true).apply { gravity = Gravity.CENTER }
        zoneSub = note("ZIP ফাইল বা পুরো ফোল্ডার বাছাই করুন।\n.git ফোল্ডার আপনাআপনি বাদ যায়।").apply { gravity = Gravity.CENTER }
        zone.addView(zoneCount, lp()); zone.addView(zoneLabel, lp(2)); zone.addView(zoneSub, lp(6))
        srcCard.addView(zone, lp(0, 12))
        val srcRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        srcRow.addView(action("ZIP ফাইল", Kind.SECONDARY) { pickZipFile() }, half(0, 5))
        srcRow.addView(action("ফোল্ডার", Kind.SECONDARY) { pickFolderDir() }, half(5, 0))
        srcCard.addView(srcRow, lp())
        homeBox.addView(srcCard, lp(0, 12))

        // আপলোড
        val upCard = card()
        upCard.addView(text("GitHub-এ পাঠান", 16f, cInk, true), lp(0, 10))
        upCard.addView(note("Commit message"), lp(0, 6))
        messageInput = field("Commit message").apply { setText("Upload via GitHub Uploader") }
        upCard.addView(messageInput, lp(0, 14))
        upCard.addView(action("আপলোড করুন", Kind.PRIMARY) { upload(false) }, lp())
        upCard.addView(note("নতুন ও বদলানো ফাইল যোগ হবে, বাকি ফাইল যেমন আছে থাকবে।"), lp(6, 14))
        upCard.addView(action("পুরো প্রজেক্ট রিপ্লেস", Kind.SECONDARY) {
            confirm("পুরো প্রজেক্ট রিপ্লেস?", "রিপোর সব পুরোনো ফাইল মুছে শুধু নতুন ফাইলগুলো থাকবে।") { upload(true) }
        }, lp())
        upCard.addView(note("রিপোর পুরোনো সব ফাইল মুছে শুধু বাছাই করা ফাইলগুলো থাকবে।"), lp(6, 0))
        homeBox.addView(upCard, lp(0, 12))

        // বিপজ্জনক কাজ
        val dangerCard = card(cDangerLine)
        dangerCard.addView(text("বিপজ্জনক কাজ", 16f, cDanger, true), lp(0, 4))
        dangerCard.addView(note("এই কাজগুলো সহজে ফেরানো যায় না। প্রতিবার নিশ্চিত করতে বলা হবে।"), lp(0, 12))
        val dRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        dRow.addView(action("সব ফাইল ডিলিট", Kind.DANGER) {
            confirm("সব ফাইল ডিলিট?", "রিপোর সব ফাইল মুছে যাবে (Git history-তে থাকবে)। একটা খালি .gitkeep রয়ে যাবে।") { deleteAllFiles() }
        }, half(0, 5))
        dRow.addView(action("রিপো ডিলিট", Kind.DANGER) { showDeleteRepoDialog() }, half(5, 0))
        dangerCard.addView(dRow, lp())
        homeBox.addView(dangerCard, lp(0, 12))

        content.addView(homeBox, lp())

        // কার্যবিবরণী
        logCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = shape(cLogBg, 16)
            visibility = View.GONE
        }
        logCard.addView(text("কার্যবিবরণী", 12.5f, Color.parseColor("#7F90A8"), true), lp(0, 8))
        logText = text("", 12f, logInfo).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.2f)
        }
        logCard.addView(logText, lp())
        content.addView(logCard, lp())

        outer.addView(ScrollView(this).apply { isFillViewport = true; addView(content) },
            LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(outer)

        renderRepo()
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

    private fun showLogin() {
        loginCard.visibility = View.VISIBLE; homeBox.visibility = View.GONE; userChip.visibility = View.GONE
    }

    private fun showHome() {
        loginCard.visibility = View.GONE; homeBox.visibility = View.VISIBLE; userChip.visibility = View.VISIBLE
    }

    // ---------- লগ / অবস্থা ----------
    private fun log(s: String, color: Int = logInfo) {
        logs.add(s to color)
        if (logs.size > 14) logs.removeAt(0)
        val sb = SpannableStringBuilder()
        logs.forEachIndexed { i, (t, c) ->
            if (i > 0) sb.append("\n")
            val st = sb.length
            sb.append(t)
            sb.setSpan(ForegroundColorSpan(c), st, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        logText.text = sb
        logCard.visibility = View.VISIBLE
    }

    private fun ok(s: String) = log("✓ $s", logOk)
    private fun fail(s: String) = log("✕ $s", logErr)
    private fun warn(s: String) = log("! $s", logWarn)

    private fun setBusy(b: Boolean) {
        busy = b
        actionViews.forEach { it.isEnabled = !b; it.alpha = if (b) 0.5f else 1f }
        if (b) {
            progressBar.isIndeterminate = true
            progressBar.visibility = View.VISIBLE
        } else {
            progressBar.visibility = View.INVISIBLE
        }
    }

    private fun setProgress(f: Float) = runOnUiThread {
        if (progressBar.isIndeterminate) progressBar.isIndeterminate = false
        progressBar.progress = (f * 100).toInt()
    }

    private fun task(block: suspend () -> Unit) {
        if (busy) return
        setBusy(true)
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val m = e.message ?: e.toString()
                fail(m)
                if (m.contains("admin rights")) {
                    warn("রিপো ডিলিটের জন্য টোকেনে delete_repo অনুমতি লাগে। নতুন Classic টোকেনে repo + delete_repo টিক দিয়ে আবার লগইন করুন।")
                }
            } finally {
                setBusy(false)
            }
        }
    }

    // ---------- রেন্ডার ----------
    private fun renderRepo() {
        val r = repos.getOrNull(selectedIdx)
        if (r == null) {
            repoName.text = if (repos.isEmpty()) "কোনো রিপো নেই" else "রিপো বাছাই করুন"
            repoMeta.text = "নতুন রিপো বানান বা রিফ্রেশ করুন"
        } else {
            repoName.text = r.fullName
            repoMeta.text = "শাখা: ${r.branch}   |   ${if (r.isPrivate) "প্রাইভেট" else "পাবলিক"}"
        }
    }

    private fun fmtSize(b: Long): String = when {
        b >= 1024L * 1024 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1024 -> String.format("%.0f KB", b / 1024.0)
        else -> "$b B"
    }

    private fun renderSource(name: String) {
        zoneCount.text = files.size.toString()
        zoneLabel.text = "টি ফাইল প্রস্তুত"
        zoneSub.text = "$name\nমোট ${fmtSize(files.sumOf { it.size })}"
    }

    private fun resetSource() {
        files = emptyList()
        zoneCount.text = "—"
        zoneLabel.text = "কিছু বাছাই করা হয়নি"
        zoneSub.text = "ZIP ফাইল বা পুরো ফোল্ডার বাছাই করুন।\n.git ফোল্ডার আপনাআপনি বাদ যায়।"
    }

    // ---------- ডায়ালগ ----------
    private fun confirm(title: String, msg: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(msg)
            .setPositiveButton("হ্যাঁ, করুন") { _, _ -> action() }
            .setNegativeButton("বাতিল", null).show()
    }

    private fun showRepoPicker() {
        if (busy) return
        if (repos.isEmpty()) { Toast.makeText(this, "কোনো রিপো নেই", Toast.LENGTH_SHORT).show(); return }
        val names = repos.map { it.fullName + if (it.isPrivate) "  (প্রাইভেট)" else "" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("রিপো বাছাই করুন")
            .setItems(names) { _, i -> selectedIdx = i; renderRepo() }
            .setNegativeButton("বাতিল", null).show()
    }

    private fun showCreateDialog() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(10), dp(22), 0) }
        val name = field("রিপোর নাম")
        val priv = CheckBox(this).apply { text = "প্রাইভেট রিপো"; isChecked = true }
        box.addView(name, lp(0, 8)); box.addView(priv, lp())
        AlertDialog.Builder(this).setTitle("নতুন রিপো").setView(box)
            .setPositiveButton("তৈরি করুন") { _, _ ->
                val n = name.text.toString().trim()
                if (n.isNotEmpty()) createRepo(n, priv.isChecked)
            }
            .setNegativeButton("বাতিল", null).show()
    }

    private fun showDeleteRepoDialog() {
        val r = repos.getOrNull(selectedIdx)
        if (r == null) { Toast.makeText(this, "আগে রিপো বাছাই করুন", Toast.LENGTH_SHORT).show(); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(22), dp(10), dp(22), 0) }
        box.addView(note("এটা ফেরত আসবে না। নিশ্চিত করতে রিপোর নাম লিখুন:\n${r.name}"), lp(0, 10))
        val typed = field(r.name)
        box.addView(typed, lp())
        AlertDialog.Builder(this).setTitle("রিপো ডিলিট").setView(box)
            .setPositiveButton("ডিলিট করুন") { _, _ ->
                if (typed.text.toString().trim() == r.name) deleteRepo()
                else Toast.makeText(this, "নাম মেলেনি, ডিলিট হয়নি", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("বাতিল", null).show()
    }

    // ---------- ফাইল পিকার ----------
    private fun pickZipFile() {
        if (busy) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(i, 1)
    }

    private fun pickFolderDir() {
        if (busy) return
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
        renderSource("ZIP: ${uri.lastPathSegment}")
        ok("${files.size}টি ফাইল পাওয়া গেছে")
    }

    private fun loadFolder(uri: Uri) = task {
        log("ফোল্ডার স্ক্যান হচ্ছে…")
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: Exception) {}
        files = withContext(Dispatchers.IO) { Sources.fromFolder(applicationContext, uri) }
        renderSource("ফোল্ডার: ${uri.lastPathSegment}")
        ok("${files.size}টি ফাইল পাওয়া গেছে")
    }

    // ---------- GitHub কাজ ----------
    private fun setRepos(list: List<Repo>, select: String?) {
        repos = list
        val idx = list.indexOfFirst { it.fullName == select }
        selectedIdx = if (idx >= 0) idx else 0
        renderRepo()
    }

    private fun repo(): Repo = repos.getOrNull(selectedIdx) ?: error("আগে রিপো বাছাই করুন")

    private suspend fun connect(t: String) {
        val c = GitHubClient(t)
        val login = c.login()
        client = c
        userName.text = login
        avatar.text = login.take(1).uppercase()
        setRepos(c.repos(), null)
        ok("লগইন সফল: $login")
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
        client = null
        setRepos(emptyList(), null)
        resetSource()
        showLogin()
    }

    private fun refreshRepos() = task {
        val cur = repos.getOrNull(selectedIdx)?.fullName
        setRepos(client!!.repos(), cur)
        ok("রিপোর তালিকা হালনাগাদ হয়েছে")
    }

    private fun createRepo(name: String, priv: Boolean) = task {
        val r = client!!.createRepo(name, priv)
        setRepos(listOf(r) + repos, r.fullName)
        ok("নতুন রিপো তৈরি: ${r.fullName}")
    }

    /** replace=false: নতুন/বদলানো ফাইল যোগ হবে, বাকি থাকবে। replace=true: পুরো প্রজেক্ট বদলে যাবে। */
    private fun upload(replace: Boolean) = task {
        val r = repo()
        val c = client!!
        val list = files.filter {
            val okSize = it.size <= Sources.MAX_SIZE
            if (!okSize) warn("বড় ফাইল বাদ: ${it.path}")
            okSize
        }
        if (list.isEmpty()) error("আগে ZIP বা ফোল্ডার বাছাই করুন")

        log("শুরু: ${r.fullName} (${list.size}টি ফাইল)")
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
        ok("${if (replace) "রিপ্লেস" else "আপলোড"} সম্পন্ন: github.com/${r.fullName}")
    }

    private fun deleteAllFiles() = task {
        val r = repo()
        val c = client!!
        val head = c.head(r) ?: error("রিপো আগে থেকেই খালি")
        val paths = c.listFiles(r, head.treeSha).filter { it != ".gitkeep" }
        if (paths.isEmpty()) { log("মোছার মতো কোনো ফাইল নেই"); return@task }
        // GitHub API পুরোপুরি খালি tree নেয় না, তাই একটা খালি .gitkeep রাখা হয়
        val keepSha = c.createBlob(r, "\n".toByteArray())
        val entries = paths.map { TreeEntry(it, null) } + TreeEntry(".gitkeep", keepSha)
        c.commit(r, head, head.treeSha, entries, "Delete all files")
        ok("${paths.size}টি ফাইল ডিলিট হয়েছে (একটা খালি .gitkeep থাকবে)")
    }

    private fun deleteRepo() = task {
        val r = repo()
        client!!.deleteRepo(r)
        ok("রিপো ডিলিট হয়েছে: ${r.fullName}")
        setRepos(repos.filter { it.fullName != r.fullName }, null)
    }
}
