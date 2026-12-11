package com.example.ghuploader

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : Activity() {

    // ---------- GitHub (dark) রঙ ----------
    private val cCanvas = Color.parseColor("#0D1117")
    private val cSubtle = Color.parseColor("#161B22")
    private val cBorder = Color.parseColor("#30363D")
    private val cBorderMuted = Color.parseColor("#21262D")
    private val cFg = Color.parseColor("#E6EDF3")
    private val cMuted = Color.parseColor("#8B949E")
    private val cBlue = Color.parseColor("#4493F8")
    private val cGreen = Color.parseColor("#238636")
    private val cGreenBorder = Color.parseColor("#2EA043")
    private val cBtn = Color.parseColor("#21262D")
    private val cBtnBorder = Color.parseColor("#3D444D")
    private val cDanger = Color.parseColor("#F85149")
    private val cDangerBorder = Color.parseColor("#7A2D2B")
    private val cDangerSolid = Color.parseColor("#DA3633")
    private val cOkText = Color.parseColor("#3FB950")
    private val cWarnText = Color.parseColor("#D29922")

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private enum class Kind { PRIMARY, SECONDARY, DANGER, DANGER_SOLID, LINK }
    private enum class Screen { LOGIN, LIST, DETAIL }
    private enum class Level { OK, ERR, WARN }

    // ---------- অবস্থা ----------
    private lateinit var prefs: SharedPreferences
    private val main = Handler(Looper.getMainLooper())
    private val pool: ExecutorService = Executors.newFixedThreadPool(4)
    @Volatile private var client: GitHubClient? = null
    private var me = ""
    private var repos: List<Repo> = emptyList()
    private var cur: Repo? = null
    private var files: List<LocalFile> = emptyList()
    private var replaceMode = false
    private var busy = false
    private var screen = Screen.LOGIN
    private val logs = mutableListOf<Pair<String, Int>>()
    private val actionViews = mutableListOf<View>()

    // ---------- ভিউ ----------
    private lateinit var barBack: IconView
    private lateinit var barLogo: ImageView
    private lateinit var barTitle: TextView
    private lateinit var avatar: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var flashBox: LinearLayout
    private lateinit var flashIcon: IconView
    private lateinit var flashText: TextView
    private lateinit var loginScreen: View
    private lateinit var listScreen: View
    private lateinit var detailScreen: View
    private lateinit var tokenInput: EditText
    private lateinit var searchInput: EditText
    private lateinit var countText: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var dName: TextView
    private lateinit var dPills: LinearLayout
    private lateinit var zoneCount: TextView
    private lateinit var zoneLabel: TextView
    private lateinit var zoneSub: TextView
    private lateinit var dotAdd: View
    private lateinit var dotReplace: View
    private lateinit var messageInput: EditText
    private lateinit var statusText: TextView
    private lateinit var logPanel: View
    private lateinit var logText: TextView

    // ---------- ডিজাইন সহায়ক ----------
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(
        fill: Int, radius: Int, stroke: Int = Color.TRANSPARENT,
        strokeDp: Int = 0, dashed: Boolean = false
    ) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(radius).toFloat()
        if (strokeDp > 0) {
            if (dashed) setStroke(dp(strokeDp), stroke, dp(6).toFloat(), dp(4).toFloat())
            else setStroke(dp(strokeDp), stroke)
        }
    }

    private fun ripple(bg: Drawable): Drawable =
        RippleDrawable(ColorStateList.valueOf(0x22FFFFFF), bg, null)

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

    private fun divider(color: Int = cBorderMuted) = View(this).apply { setBackgroundColor(color) }

    private fun pill(t: String, color: Int = cMuted) = text(t, 11.5f, color).apply {
        setPadding(dp(8), dp(1), dp(8), dp(2))
        background = shape(Color.TRANSPARENT, 20, cBorder, 1)
    }

    private fun field(hint: String, pwd: Boolean = false, mono: Boolean = false) = EditText(this).apply {
        this.hint = hint
        textSize = 14.5f
        setTextColor(cFg)
        setHintTextColor(Color.parseColor("#6E7681"))
        inputType = if (pwd) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        else InputType.TYPE_CLASS_TEXT
        setSingleLine()
        if (mono) typeface = Typeface.MONOSPACE
        background = shape(cCanvas, 6, cBorder, 1)
        setPadding(dp(12), dp(10), dp(12), dp(10))
        setOnFocusChangeListener { v, f ->
            v.background = if (f) shape(cCanvas, 6, cBlue, 2) else shape(cCanvas, 6, cBorder, 1)
        }
    }

    private fun EditText.onChange(f: () -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { f() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun button(
        label: String, kind: Kind, icon: IconView.Type? = null,
        track: Boolean = true, onClick: () -> Unit
    ): LinearLayout {
        val fg = when (kind) {
            Kind.PRIMARY, Kind.DANGER_SOLID -> Color.WHITE
            Kind.SECONDARY -> cFg
            Kind.DANGER -> cDanger
            Kind.LINK -> cBlue
        }
        val bg = when (kind) {
            Kind.PRIMARY -> shape(cGreen, 6, cGreenBorder, 1)
            Kind.SECONDARY -> shape(cBtn, 6, cBtnBorder, 1)
            Kind.DANGER -> shape(cCanvas, 6, cDangerBorder, 1)
            Kind.DANGER_SOLID -> shape(cDangerSolid, 6, cDangerSolid, 1)
            Kind.LINK -> shape(Color.TRANSPARENT, 6)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(44)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = ripple(bg)
            isClickable = true
            if (icon != null) {
                addView(IconView(context, icon, fg, 18),
                    LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
            }
            addView(text(label, 14.5f, fg, true))
            setOnClickListener { onClick() }
            if (track) actionViews.add(this)
        }
    }

    /** GitHub-এর Box: হেডার স্ট্রিপ + বডি। (বক্স, বডি) ফেরত দেয়। */
    private fun panel(title: String, titleColor: Int = cFg, border: Int = cBorder): Pair<LinearLayout, LinearLayout> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(1), dp(1), dp(1))
            background = shape(cCanvas, 6, border, 1)
        }
        val head = text(title, 14f, titleColor, true).apply {
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(cSubtle)
                val r = dp(5).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        box.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        box.addView(divider(border), LinearLayout.LayoutParams(MATCH, dp(1)))
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        box.addView(body, LinearLayout.LayoutParams(MATCH, WRAP))
        return box to body
    }

    private fun ui(f: () -> Unit) { main.post { f() } }

    // ---------- স্ক্রিন তৈরি ----------
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = getSharedPreferences("gh", Context.MODE_PRIVATE)
        window.statusBarColor = cSubtle
        window.navigationBarColor = cCanvas

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(cCanvas) }
        root.addView(buildAppBar(), LinearLayout.LayoutParams(MATCH, WRAP))
        root.addView(divider(cBorder), LinearLayout.LayoutParams(MATCH, dp(1)))

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.INVISIBLE
            progressTintList = ColorStateList.valueOf(cGreenBorder)
            indeterminateTintList = ColorStateList.valueOf(cGreenBorder)
            progressBackgroundTintList = ColorStateList.valueOf(cBorderMuted)
        }
        root.addView(progressBar, LinearLayout.LayoutParams(MATCH, dp(3)))

        flashBox = buildFlash()
        root.addView(flashBox, LinearLayout.LayoutParams(MATCH, WRAP).apply {
            setMargins(dp(12), dp(12), dp(12), 0)
        })

        val holder = FrameLayout(this)
        loginScreen = buildLogin(); listScreen = buildList(); detailScreen = buildDetail()
        holder.addView(loginScreen, FrameLayout.LayoutParams(MATCH, MATCH))
        holder.addView(listScreen, FrameLayout.LayoutParams(MATCH, MATCH))
        holder.addView(detailScreen, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(holder, LinearLayout.LayoutParams(MATCH, 0, 1f))
        setContentView(root)

        renderMode()
        history.addAll(prefs.getString("upload_history_text", "").orEmpty()
            .split("\\n").filter { it.isNotBlank() }.take(30))
        val saved = prefs.getString("token_enc", null)?.let {
            runCatching { TokenVault.decrypt(it) }.getOrNull()
        } ?: prefs.getString("token", null)
        if (saved != null) {
            show(Screen.LIST)
            runTask { connect(saved) }
        } else show(Screen.LOGIN)
    }

    override fun onDestroy() {
        super.onDestroy()
        pool.shutdownNow()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (screen == Screen.DETAIL) show(Screen.LIST) else super.onBackPressed()
    }

    private fun buildAppBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(cSubtle)
            setPadding(dp(8), dp(8), dp(14), dp(8))
        }
        barBack = IconView(this, IconView.Type.CHEVRON_LEFT, cFg, 22).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = ripple(shape(Color.TRANSPARENT, 20))
            isClickable = true
            setOnClickListener { show(Screen.LIST) }
        }
        bar.addView(barBack, LinearLayout.LayoutParams(WRAP, WRAP))
        barLogo = ImageView(this).apply { setImageResource(R.drawable.ic_mark) }
        bar.addView(barLogo, LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginStart = dp(6); marginEnd = dp(2) })
        barTitle = text("GitHub Uploader", 17f, cFg, true).apply {
            maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
        }
        bar.addView(barTitle, LinearLayout.LayoutParams(0, WRAP, 1f))
        avatar = text("?", 14f, cFg, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(cBtn)
                setStroke(dp(1), cBtnBorder)
            }
            isClickable = true
            setOnClickListener { showAccountDialog() }
        }
        bar.addView(avatar, LinearLayout.LayoutParams(dp(34), dp(34)))
        return bar
    }

    private fun buildFlash(): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(dp(14), dp(12), dp(8), dp(12))
            visibility = View.GONE
        }
        flashIcon = IconView(this, IconView.Type.INFO, cFg, 18)
        box.addView(flashIcon, LinearLayout.LayoutParams(WRAP, WRAP).apply { topMargin = dp(1); marginEnd = dp(10) })
        flashText = text("", 13.5f, cFg).apply { setLineSpacing(0f, 1.15f) }
        box.addView(flashText, LinearLayout.LayoutParams(0, WRAP, 1f))
        val close = IconView(this, IconView.Type.CLOSE, cMuted, 16).apply {
            setPadding(dp(6), dp(2), dp(6), dp(2))
            isClickable = true
            setOnClickListener { box.visibility = View.GONE }
        }
        box.addView(close, LinearLayout.LayoutParams(WRAP, WRAP))
        return box
    }

    private fun buildLogin(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(36), dp(20), dp(28))
        }
        col.addView(ImageView(this).apply { setImageResource(R.drawable.ic_mark) },
            LinearLayout.LayoutParams(dp(76), dp(76)))
        col.addView(text("GitHub Uploader", 24f, cFg, true).apply { gravity = Gravity.CENTER }, lp(16, 4))
        col.addView(note("পুরো প্রজেক্ট এক ক্লিকে আপলোড, রিপ্লেস বা ডিলিট").apply { gravity = Gravity.CENTER }, lp(0, 24))

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = shape(cSubtle, 6, cBorder, 1)
        }
        box.addView(text("Personal access token", 14f, cFg, true), lp(0, 8))
        tokenInput = field("ghp_…", pwd = true, mono = true)
        box.addView(tokenInput, lp(0, 8))
        box.addView(note("প্রয়োজনীয় অনুমতি: repo, delete_repo, workflow"), lp(0, 4))
        box.addView(text("→ অনুমতি দেওয়া টোকেন তৈরি করুন", 13f, cBlue).apply {
            setPadding(0, dp(6), 0, dp(6)); isClickable = true
            setOnClickListener { openUrl("https://github.com/settings/tokens/new?scopes=repo,delete_repo,workflow&description=GitHub%20Uploader") }
        }, lp(0, 10))
        box.addView(button("Sign in", Kind.PRIMARY) { signIn() }, lp())
        col.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(note("টোকেন শুধু এই ফোনে, অ্যাপের নিজস্ব স্টোরেজে থাকে।").apply { gravity = Gravity.CENTER }, lp(14))
        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun buildList(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        searchInput = field("Find a repository…")
        searchInput.onChange { renderList() }
        top.addView(searchInput, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(10) })
        top.addView(button("New", Kind.PRIMARY, IconView.Type.PLUS) { showCreateDialog() }, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(top, lp(0, 16))

        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        countText = text("Repositories", 14f, cFg, true)
        head.addView(countText, LinearLayout.LayoutParams(0, WRAP, 1f))
        val refresh = IconView(this, IconView.Type.REFRESH, cMuted, 20).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = ripple(shape(Color.TRANSPARENT, 20))
            isClickable = true
            setOnClickListener { refreshRepos() }
        }
        actionViews.add(refresh)
        head.addView(refresh, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(head, lp(0, 8))

        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(1), dp(1), dp(1))
            background = shape(cCanvas, 6, cBorder, 1)
        }
        col.addView(listBox, LinearLayout.LayoutParams(MATCH, WRAP))
        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun buildDetail(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }

        // রিপো পরিচিতি
        val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nameRow.addView(IconView(this, IconView.Type.REPO, cMuted, 22), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        dName = text("", 18f, cBlue, true).apply { setLineSpacing(0f, 1.1f) }
        nameRow.addView(dName, LinearLayout.LayoutParams(0, WRAP, 1f))
        col.addView(nameRow, lp(0, 10))
        dPills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(dPills, lp(0, 6))
        col.addView(text("GitHub-এ খুলুন ↗", 13f, cBlue).apply {
            setPadding(0, dp(6), 0, dp(6)); isClickable = true
            setOnClickListener { cur?.let { openUrl("https://github.com/${it.fullName}") } }
        }, lp(0, 14))

        // আপলোড প্যানেল
        val (upBox, up) = panel("Upload files")
        val zone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(20), dp(16), dp(20))
            background = shape(cSubtle, 6, cBtnBorder, 1, dashed = true)
        }
        zoneCount = text("—", 30f, cFg, true).apply { gravity = Gravity.CENTER }
        zoneLabel = text("কিছু বাছাই করা হয়নি", 14f, cFg, true).apply { gravity = Gravity.CENTER }
        zoneSub = note("ZIP ফাইল বা পুরো ফোল্ডার বাছাই করুন।\n.git, .gradle ও build ফোল্ডার বাদ যাবে।").apply { gravity = Gravity.CENTER }
        zone.addView(zoneCount, lp()); zone.addView(zoneLabel, lp(2)); zone.addView(zoneSub, lp(6))
        up.addView(zone, lp(0, 12))
        val srcRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        srcRow.addView(button("ZIP ফাইল", Kind.SECONDARY, IconView.Type.ZIP) { pickZipFile() }, half(0, 5))
        srcRow.addView(button("ফোল্ডার", Kind.SECONDARY, IconView.Type.FOLDER) { pickFolderDir() }, half(5, 0))
        up.addView(srcRow, lp(0, 18))

        up.addView(text("Commit type", 13.5f, cFg, true), lp(0, 4))
        up.addView(modeRow("যোগ / আপডেট", "নতুন ও বদলানো ফাইল যোগ হবে, বাকি ফাইল যেমন আছে থাকবে।", false), lp())
        up.addView(modeRow("পুরো প্রজেক্ট রিপ্লেস", "রিপোর সব পুরোনো ফাইল মুছে শুধু বাছাই করা ফাইলগুলো থাকবে।", true), lp(0, 14))

        up.addView(text("Commit message", 13.5f, cFg, true), lp(0, 6))
        messageInput = field("Update via GitHub Uploader").apply { setText("Update via GitHub Uploader") }
        up.addView(messageInput, lp(0, 14))
        up.addView(button("Commit changes", Kind.PRIMARY, IconView.Type.UPLOAD) { onCommit() }, lp())
        val taskActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        taskActions.addView(button("Cancel upload", Kind.DANGER, track = false) { cancelUpload() }, half(0, 5))
        taskActions.addView(button("Retry last upload", Kind.SECONDARY) { retryUpload() }, half(5, 0))
        up.addView(taskActions, lp(8))
        up.addView(button("Upload history", Kind.LINK) { showHistory() }, lp(8))
        statusText = text("", 12f, cMuted).apply { typeface = Typeface.MONOSPACE; visibility = View.GONE }
        up.addView(statusText, lp(10))
        col.addView(upBox, lp(0, 16))

        // Danger Zone
        val (dzBox, dz) = panel("Danger Zone", cDanger, cDangerBorder)
        dz.addView(text("সব ফাইল ডিলিট", 14.5f, cFg, true), lp())
        dz.addView(note("রিপোর সব ফাইল মুছে যাবে (Git history-তে থাকবে)। GitHub খালি tree নেয় না, তাই একটা খালি .gitkeep থেকে যায়।"), lp(2, 10))
        dz.addView(button("Delete all files", Kind.DANGER, IconView.Type.TRASH) {
            confirm("সব ফাইল ডিলিট?", "রিপোর সব ফাইল মুছে যাবে।", "Delete all files") { deleteAllFiles() }
        }, lp(0, 16))
        dz.addView(divider(cDangerBorder), LinearLayout.LayoutParams(MATCH, dp(1)))
        dz.addView(text("এই রিপো ডিলিট", 14.5f, cFg, true), lp(16))
        dz.addView(note("রিপো ও তার সব কিছু চিরতরে মুছে যাবে। এটা ফেরত আসে না।"), lp(2, 10))
        dz.addView(button("Delete this repository", Kind.DANGER, IconView.Type.TRASH) { showDeleteRepoDialog() }, lp())
        col.addView(dzBox, lp(0, 16))

        // Activity
        val (logBox, lg) = panel("Activity")
        logText = text("", 12f, cMuted).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setLineSpacing(0f, 1.2f)
        }
        lg.addView(logText, lp())
        logPanel = logBox
        logBox.visibility = View.GONE
        col.addView(logBox, lp())

        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun ring(selected: Boolean) = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(cCanvas)
        setStroke(dp(if (selected) 5 else 2), if (selected) cBlue else cBtnBorder)
    }

    private fun modeRow(title: String, desc: String, replace: Boolean): LinearLayout {
        val dot = View(this)
        if (replace) dotReplace = dot else dotAdd = dot
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(4), dp(8), dp(4), dp(8))
            isClickable = true
            addView(dot, LinearLayout.LayoutParams(dp(18), dp(18)).apply { topMargin = dp(2); marginEnd = dp(12) })
            val c = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            c.addView(text(title, 14.5f, cFg, true), lp())
            c.addView(note(desc), lp(2))
            addView(c, LinearLayout.LayoutParams(0, WRAP, 1f))
            setOnClickListener { replaceMode = replace; renderMode() }
        }
    }

    private fun renderMode() {
        dotAdd.background = ring(!replaceMode)
        dotReplace.background = ring(replaceMode)
    }

    // ---------- স্ক্রিন বদল ও রেন্ডার ----------
    private fun show(s: Screen) {
        screen = s
        loginScreen.visibility = if (s == Screen.LOGIN) View.VISIBLE else View.GONE
        listScreen.visibility = if (s == Screen.LIST) View.VISIBLE else View.GONE
        detailScreen.visibility = if (s == Screen.DETAIL) View.VISIBLE else View.GONE
        barBack.visibility = if (s == Screen.DETAIL) View.VISIBLE else View.GONE
        barLogo.visibility = if (s == Screen.DETAIL) View.GONE else View.VISIBLE
        avatar.visibility = if (s == Screen.LOGIN) View.GONE else View.VISIBLE
        barTitle.text = if (s == Screen.DETAIL) (cur?.name ?: "") else "GitHub Uploader"
        if (s == Screen.LIST) renderList()
    }

    private fun renderList() {
        listBox.removeAllViews()
        val q = searchInput.text.toString().trim().lowercase()
        val shown = repos.filter { q.isEmpty() || it.fullName.lowercase().contains(q) }
        countText.text = "Repositories  ·  ${shown.size}"
        if (shown.isEmpty()) {
            listBox.addView(text(
                if (repos.isEmpty()) "কোনো রিপোজিটরি নেই। New চেপে নতুন বানান।" else "কিছু পাওয়া যায়নি",
                13.5f, cMuted
            ).apply { gravity = Gravity.CENTER; setPadding(dp(16), dp(32), dp(16), dp(32)) })
            return
        }
        shown.forEachIndexed { i, r ->
            if (i > 0) listBox.addView(divider(), LinearLayout.LayoutParams(MATCH, dp(1)))
            listBox.addView(repoRow(r), LinearLayout.LayoutParams(MATCH, WRAP))
        }
    }

    private fun visibilityPill(r: Repo) = pill(if (r.isPrivate) "Private" else "Public")

    private fun repoRow(r: Repo): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(14), dp(10), dp(14))
        background = ripple(shape(Color.TRANSPARENT, 5))
        isClickable = true
        addView(IconView(context, IconView.Type.REPO, cMuted, 20),
            LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(12) })
        val c = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        c.addView(text(r.fullName, 15f, cFg, true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, lp())
        val meta = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        meta.addView(visibilityPill(r), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        meta.addView(IconView(context, IconView.Type.BRANCH, cMuted, 14), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(4) })
        meta.addView(text(r.branch, 12.5f, cMuted))
        c.addView(meta, lp(6))
        addView(c, LinearLayout.LayoutParams(0, WRAP, 1f))
        addView(IconView(context, IconView.Type.CHEVRON_RIGHT, cMuted, 20))
        setOnClickListener { openRepo(r) }
    }

    private fun openRepo(r: Repo) {
        cur = r
        dName.text = r.fullName
        dPills.removeAllViews()
        dPills.addView(visibilityPill(r), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        dPills.addView(IconView(this, IconView.Type.BRANCH, cMuted, 14), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(4) })
        dPills.addView(text(r.branch, 12.5f, cMuted))
        statusText.visibility = View.GONE
        show(Screen.DETAIL)
        (detailScreen as ScrollView).scrollTo(0, 0)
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
        zoneSub.text = "ZIP ফাইল বা পুরো ফোল্ডার বাছাই করুন।\n.git, .gradle ও build ফোল্ডার বাদ যাবে।"
    }

    // ---------- বার্তা / লগ ----------
    private fun flash(level: Level, msg: String) {
        val bg: Int
        val border: Int
        val tint: Int
        val icon: IconView.Type
        when (level) {
            Level.OK -> {
                bg = Color.parseColor("#0F2A1A"); border = Color.parseColor("#1F6F3A")
                tint = cOkText; icon = IconView.Type.CHECK
            }
            Level.ERR -> {
                bg = Color.parseColor("#2D1417"); border = cDangerBorder
                tint = cDanger; icon = IconView.Type.ALERT
            }
            Level.WARN -> {
                bg = Color.parseColor("#2A2210"); border = Color.parseColor("#6B5217")
                tint = cWarnText; icon = IconView.Type.ALERT
            }
        }
        flashBox.background = shape(bg, 6, border, 1)
        flashIcon.type = icon
        flashIcon.tint = tint
        flashText.text = msg
        flashBox.visibility = View.VISIBLE
    }

    private fun log(s: String, color: Int = cMuted) {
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
        logPanel.visibility = View.VISIBLE
    }

    private fun ok(s: String) { log("✓ $s", cOkText); flash(Level.OK, s) }
    private fun fail(s: String) { log("✕ $s", cDanger); flash(Level.ERR, s) }
    private fun warn(s: String) { log("! $s", cWarnText); flash(Level.WARN, s) }

    private fun setBusy(b: Boolean) {
        busy = b
        actionViews.forEach { it.isEnabled = !b; it.alpha = if (b) 0.5f else 1f }
        if (b) {
            progressBar.isIndeterminate = true
            progressBar.visibility = View.VISIBLE
        } else {
            progressBar.visibility = View.INVISIBLE
            statusText.visibility = View.GONE
        }
    }

    private fun setProgress(n: Int, total: Int, path: String) {
        if (progressBar.isIndeterminate) progressBar.isIndeterminate = false
        progressBar.progress = n * 95 / total
        statusText.visibility = View.VISIBLE
        statusText.text = "$n / $total · $path"
    }

    /** block ব্যাকগ্রাউন্ড থ্রেডে চলে; UI বদলাতে ui { } ব্যবহার করুন। */
    private fun runTask(block: () -> Unit) {
        if (busy) return
        cancelRequested.set(false)
        setBusy(true)
        Thread {
            try {
                block()
            } catch (e: Exception) {
                val m = e.message ?: e.toString()
                ui {
                    fail(m)
                    if (m.contains("admin rights")) {
                        warn("রিপো ডিলিটের জন্য টোকেনে delete_repo অনুমতি লাগে। নতুন Classic টোকেনে repo + delete_repo টিক দিয়ে আবার সাইন ইন করুন।")
                    } else if (m.contains("workflow", true)) {
                        warn("টোকেনে workflow অনুমতি নেই। .github/workflows পাঠাতে হলে টোকেনে workflow টিক দিন।")
                    }
                }
            } finally {
                ui { setBusy(false) }
            }
        }.start()
    }

    private fun cancelUpload() {
        if (!busy) return
        cancelRequested.set(true)
        warn("কাজ বাতিলের অনুরোধ পাঠানো হয়েছে। চলমান নেটওয়ার্ক অনুরোধ শেষ হলে থামবে।")
    }

    private fun retryUpload() {
        val last = lastUpload ?: run { warn("আবার চেষ্টা করার মতো কোনো আপলোড নেই"); return }
        val (repo, selected, options) = last
        runTask { upload(repo, selected, options.first, options.second) }
    }

    private fun showHistory() {
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val entries = history.take(20)
        if (entries.isEmpty()) content.addView(note("এখনো কোনো সফল আপলোড নেই।"))
        else entries.forEach { content.addView(note(it), lp(0, 8)) }
        dialog("Upload history", content, "বন্ধ করুন", Kind.SECONDARY) { }
    }

    private fun saveHistory(message: String) {
        history.add(0, "${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())} · $message")
        while (history.size > 30) history.removeAt(history.lastIndex)
        prefs.edit().putString("upload_history_text", history.joinToString("\\n")).apply()
    }

    // ---------- ডায়ালগ ----------
    /** ঠিক আছে-বোতামটা ফেরত দেয় (দরকারে disable করার জন্য)। */
    private fun dialog(title: String, body: View?, okText: String, okKind: Kind = Kind.PRIMARY, onOk: () -> Unit): View {
        val d = Dialog(this)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = shape(cSubtle, 12, cBorder, 1)
        }
        box.addView(text(title, 17f, cFg, true), lp(0, 10))
        if (body != null) box.addView(body, lp(0, 16))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(button("বাতিল", Kind.SECONDARY, track = false) { d.dismiss() }, half(0, 6))
        val okBtn = button(okText, okKind, track = false) { d.dismiss(); onOk() }
        row.addView(okBtn, half(6, 0))
        box.addView(row, lp())
        d.setContentView(box)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((resources.displayMetrics.widthPixels * 0.92f).toInt(), WRAP)
        }
        d.show()
        return okBtn
    }

    private fun confirm(title: String, msg: String, okText: String, onOk: () -> Unit) {
        dialog(title, note(msg).apply { textSize = 14f }, okText, Kind.DANGER_SOLID, onOk)
    }

    private fun showCreateDialog() {
        if (busy) return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = field("রিপোর নাম")
        val priv = CheckBox(this).apply {
            text = "প্রাইভেট রিপো"; isChecked = true; setTextColor(cFg)
            buttonTintList = ColorStateList.valueOf(cGreenBorder)
        }
        box.addView(name, lp(0, 8)); box.addView(priv, lp())
        dialog("নতুন রিপোজিটরি", box, "Create repository") {
            val n = name.text.toString().trim()
            if (n.isNotEmpty()) createRepo(n, priv.isChecked)
        }
    }

    private fun showDeleteRepoDialog() {
        val r = cur ?: return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(note("এটা ফেরত আসবে না। নিশ্চিত করতে রিপোর নাম লিখুন:").apply { textSize = 13.5f }, lp(0, 4))
        box.addView(text(r.name, 14f, cFg, true).apply { typeface = Typeface.MONOSPACE }, lp(0, 10))
        val typed = field(r.name, mono = true)
        box.addView(typed, lp())
        val okBtn = dialog("রিপো ডিলিট", box, "Delete this repository", Kind.DANGER_SOLID) { deleteRepo(r) }
        okBtn.isEnabled = false; okBtn.alpha = 0.5f
        typed.onChange {
            val m = typed.text.toString().trim() == r.name
            okBtn.isEnabled = m; okBtn.alpha = if (m) 1f else 0.5f
        }
    }

    private fun showAccountDialog() {
        val b = note("Signed in as").apply { textSize = 13.5f }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(b, lp())
        box.addView(text(me, 16f, cFg, true), lp(2))
        dialog("অ্যাকাউন্ট", box, "Sign out", Kind.DANGER_SOLID) { signOut() }
    }

    private fun openUrl(u: String) {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (_: Exception) {}
    }

    // ---------- ফাইল পিকার ----------
    private fun pickZipFile() {
        if (busy) return
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), 1)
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
            1 -> runTask {
                ui { log("ZIP পড়া হচ্ছে…") }
                val list = Sources.fromZip(applicationContext, uri)
                ui { files = list; renderSource("ZIP: ${uri.lastPathSegment}"); ok("${list.size}টি ফাইল পাওয়া গেছে") }
            }
            2 -> {
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                runTask {
                    ui { log("ফোল্ডার স্ক্যান হচ্ছে…") }
                    val list = Sources.fromFolder(applicationContext, uri)
                    ui { files = list; renderSource("ফোল্ডার: ${uri.lastPathSegment}"); ok("${list.size}টি ফাইল পাওয়া গেছে") }
                }
            }
        }
    }

    // ---------- GitHub কাজ ----------
    private fun connect(t: String) {
        val c = GitHubClient(t)
        val login = c.login()
        val list = c.repos()
        client = c
        ui {
            me = login
            avatar.text = login.take(1).uppercase()
            repos = list
            ok("সাইন ইন সফল: $login")
            show(Screen.LIST)
        }
    }

    private fun signIn() {
        val t = tokenInput.text.toString().trim()
        if (t.isEmpty()) { fail("আগে টোকেন দিন"); return }
        runTask {
            connect(t)
            prefs.edit().putString("token_enc", TokenVault.encrypt(t)).remove("token").apply()
            ui { tokenInput.setText("") }
        }
    }

    private fun signOut() {
        if (busy) return
        prefs.edit().remove("token_enc").remove("token").apply()
        client = null; me = ""; repos = emptyList(); cur = null
        resetSource()
        flashBox.visibility = View.GONE
        show(Screen.LOGIN)
    }

    private fun refreshRepos() {
        runTask {
            val list = client!!.repos()
            ui { repos = list; renderList(); ok("তালিকা হালনাগাদ হয়েছে") }
        }
    }

    private fun createRepo(name: String, priv: Boolean) {
        runTask {
            val r = client!!.createRepo(name, priv)
            ui { repos = listOf(r) + repos; ok("নতুন রিপো তৈরি: ${r.fullName}"); openRepo(r) }
        }
    }

    private fun onCommit() {
        val r = cur ?: return
        if (files.isEmpty()) { fail("আগে ZIP বা ফোল্ডার বাছাই করুন"); return }
        val replace = replaceMode
        val msg = messageInput.text.toString().ifBlank { "Update" }
        val list = files
        val go = { runTask { upload(r, list, replace, msg) } }
        if (replace) {
            confirm("পুরো প্রজেক্ট রিপ্লেস?", "রিপোর সব পুরোনো ফাইল মুছে শুধু নতুন ফাইলগুলো থাকবে।", "হ্যাঁ, রিপ্লেস করুন") { go() }
        } else go()
    }

    /** replace=false: নতুন/বদলানো ফাইল যোগ হবে, বাকি থাকবে। replace=true: পুরো প্রজেক্ট বদলে যাবে। */
    private fun upload(r: Repo, all: List<LocalFile>, replace: Boolean, msg: String) {
        val c = client!!
        lastUpload = Triple(r, all, Pair(replace, msg))
        val invalid = all.firstOrNull {
            it.path.isBlank() || it.path.startsWith("/") ||
                it.path.split('/').any { part -> part.isBlank() || part == "." || part == ".." } ||
                it.path.contains("\\")
        }
        if (invalid != null) throw GitHubException("নিরাপত্তার কারণে অবৈধ ফাইল পাথ বাদ: ${invalid.path}")
        val duplicates = all.groupBy { it.path }.filterValues { it.size > 1 }.keys
        if (duplicates.isNotEmpty()) throw GitHubException("একই পাথে একাধিক ফাইল আছে: ${duplicates.first()}")
        val tooLarge = all.firstOrNull { it.size > Sources.MAX_SIZE }
        if (tooLarge != null) throw GitHubException("ফাইল 40 MB সীমা ছাড়িয়েছে: ${tooLarge.path}")
        val totalBytes = all.sumOf { it.size }
        if (totalBytes > 200L * 1024 * 1024) throw GitHubException("একবারে সর্বোচ্চ মোট 200 MB আপলোড করা যাবে")
        val list = all
        if (list.isEmpty()) throw GitHubException("আপলোড করার মতো ফাইল নেই")
        ui { log("শুরু: ${r.fullName} (${list.size}টি ফাইল)") }

        var head = c.head(r)
        if (head == null) {
            c.initEmpty(r)
            head = c.head(r) ?: throw GitHubException("খালি রিপো ইনিশিয়ালাইজ করা যায়নি")
        } else if (!replace) {
            val existing = c.listFiles(r, head.treeSha).toHashSet()
            val conflicts = list.map { it.path }.filter { it in existing }
            if (conflicts.isNotEmpty()) {
                ui { warn("${conflicts.size}টি ফাইল রিপোতে আগে থেকেই আছে; একই path-এর ফাইল নতুন কনটেন্ট দিয়ে আপডেট হবে।") }
                ui { log("ওভাররাইট হবে: ${conflicts.take(8).joinToString(", ")}") }
            }
        }

        val done = AtomicInteger(0)
        val futures = list.map { f ->
            pool.submit(Callable {
                if (cancelRequested.get()) throw GitHubException("আপলোড বাতিল করা হয়েছে")
                val bytes = f.read()
                if (bytes.size.toLong() > Sources.MAX_SIZE) throw GitHubException("ফাইলের প্রকৃত সাইজ 40 MB সীমা ছাড়িয়েছে: ${f.path}")
                val sha = c.createBlob(r, bytes)
                if (cancelRequested.get()) throw GitHubException("আপলোড বাতিল করা হয়েছে")
                val n = done.incrementAndGet()
                ui { setProgress(n, list.size, f.path) }
                TreeEntry(f.path, sha)
            })
        }
        val entries = try {
            futures.map { it.get() }
        } catch (e: ExecutionException) {
            futures.forEach { it.cancel(true) }
            throw (e.cause as? Exception) ?: e
        }
        if (cancelRequested.get()) throw GitHubException("আপলোড বাতিল করা হয়েছে; কোনো commit করা হয়নি")
        c.commit(r, head, if (replace) null else head.treeSha, entries, msg)
        ui {
            saveHistory("${r.fullName} · ${list.size} files · ${fmtSize(totalBytes)}")
            ok("${if (replace) "রিপ্লেস" else "আপলোড"} সম্পন্ন: github.com/${r.fullName}")
        }
    }

    private fun deleteAllFiles() {
        val r = cur ?: return
        runTask {
            val c = client!!
            val head = c.head(r) ?: throw GitHubException("রিপো আগে থেকেই খালি")
            val paths = c.listFiles(r, head.treeSha).filter { it != ".gitkeep" }
            if (paths.isEmpty()) { ui { log("মোছার মতো কোনো ফাইল নেই") }; return@runTask }
            val keepSha = c.createBlob(r, "\n".toByteArray())
            val entries = paths.map { TreeEntry(it, null) } + TreeEntry(".gitkeep", keepSha)
            c.commit(r, head, head.treeSha, entries, "Delete all files")
            ui { ok("${paths.size}টি ফাইল ডিলিট হয়েছে (একটা খালি .gitkeep থাকবে)") }
        }
    }

    private fun deleteRepo(r: Repo) {
        runTask {
            client!!.deleteRepo(r)
            ui {
                repos = repos.filter { it.fullName != r.fullName }
                cur = null
                ok("রিপো ডিলিট হয়েছে: ${r.fullName}")
                show(Screen.LIST)
            }
        }
    }
}
