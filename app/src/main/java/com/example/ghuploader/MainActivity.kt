package com.example.ghuploader

import android.animation.ArgbEvaluator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.annotation.SuppressLint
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
import android.text.style.StyleSpan
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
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
    private val cDangerSoft = Color.parseColor("#3B1219")
    private val cOkText = Color.parseColor("#3FB950")
    private val cWarnText = Color.parseColor("#D29922")

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private enum class Kind { PRIMARY, SECONDARY, DANGER, DANGER_SOLID }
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
    private var flashSeq = 0
    private var segFill = cBtn
    private var logOpen = false
    private var spinAnim: ObjectAnimator? = null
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
    private lateinit var detailScreen: ScrollView
    private lateinit var loginLogo: ImageView
    private lateinit var tokenInput: EditText
    private lateinit var searchInput: EditText
    private lateinit var countText: TextView
    private lateinit var refreshIcon: IconView
    private lateinit var listBox: LinearLayout
    private lateinit var dName: TextView
    private lateinit var dPills: LinearLayout
    private lateinit var zoneCount: TextView
    private lateinit var zoneLabel: TextView
    private lateinit var zoneSub: TextView
    private lateinit var segIndicator: View
    private lateinit var segAdd: TextView
    private lateinit var segRep: TextView
    private lateinit var modeDesc: TextView
    private lateinit var messageInput: EditText
    private lateinit var statusRow: LinearLayout
    private lateinit var spin: IconView
    private lateinit var statusText: TextView
    private lateinit var logPanel: View
    private lateinit var logBody: LinearLayout
    private lateinit var logChevron: IconView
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

    private fun EditText.onChange(f: () -> Unit) {
        addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) { f() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    // ---------- অ্যানিমেশন সহায়ক ----------
    private fun enter(v: View, delay: Long = 0, dy: Int = 12) {
        v.alpha = 0f
        v.translationY = dp(dy).toFloat()
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(280)
            .setInterpolator(DecelerateInterpolator()).start()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun pressable(v: View) {
        v.setOnTouchListener { view, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                    view.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
    }

    // ---------- ফিল্ড / বোতাম / প্যানেল ----------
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

    /** আইকনসহ সার্চ বক্স: (বক্স, ইনপুট) */
    private fun searchField(hint: String): Pair<LinearLayout, EditText> {
        val et = EditText(this).apply {
            this.hint = hint
            textSize = 14.5f
            setTextColor(cFg)
            setHintTextColor(Color.parseColor("#6E7681"))
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine()
            background = null
            setPadding(dp(10), dp(10), dp(12), dp(10))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = shape(cCanvas, 6, cBorder, 1)
            setPadding(dp(12), 0, 0, 0)
        }
        box.addView(IconView(this, IconView.Type.SEARCH, cMuted, 18))
        box.addView(et, LinearLayout.LayoutParams(0, WRAP, 1f))
        et.setOnFocusChangeListener { _, f ->
            box.background = if (f) shape(cCanvas, 6, cBlue, 2) else shape(cCanvas, 6, cBorder, 1)
        }
        return box to et
    }

    private fun button(
        label: String, kind: Kind, icon: IconView.Type? = null,
        track: Boolean = true, onClick: () -> Unit
    ): LinearLayout {
        val fg = when (kind) {
            Kind.PRIMARY, Kind.DANGER_SOLID -> Color.WHITE
            Kind.SECONDARY -> cFg
            Kind.DANGER -> cDanger
        }
        val bg = when (kind) {
            Kind.PRIMARY -> shape(cGreen, 6, cGreenBorder, 1)
            Kind.SECONDARY -> shape(cBtn, 6, cBtnBorder, 1)
            Kind.DANGER -> shape(cCanvas, 6, cDangerBorder, 1)
            Kind.DANGER_SOLID -> shape(cDangerSolid, 6, cDangerSolid, 1)
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            minimumHeight = dp(46)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            background = ripple(bg)
            isClickable = true
            if (icon != null) {
                addView(IconView(context, icon, fg, 18),
                    LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
            }
            addView(text(label, 14.5f, fg, true))
            setOnClickListener { onClick() }
            pressable(this)
            if (track) actionViews.add(this)
        }
    }

    /** GitHub-এর Box: আইকনসহ হেডার স্ট্রিপ + বডি। (বক্স, বডি) ফেরত দেয়; হেডার = বক্সের প্রথম চাইল্ড। */
    private fun panel(
        title: String, icon: IconView.Type? = null,
        titleColor: Int = cFg, border: Int = cBorder, trailing: View? = null
    ): Pair<LinearLayout, LinearLayout> {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(1), dp(1), dp(1))
            background = shape(cCanvas, 6, border, 1)
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(cSubtle)
                val r = dp(5).toFloat()
                cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
            }
        }
        if (icon != null) {
            head.addView(IconView(this, icon, titleColor, 18), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        }
        head.addView(text(title, 14.5f, titleColor, true), LinearLayout.LayoutParams(0, WRAP, 1f))
        if (trailing != null) head.addView(trailing, LinearLayout.LayoutParams(WRAP, WRAP))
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

        setMode(false, animate = false)
        val saved = prefs.getString("token", null)
        if (saved != null) {
            show(Screen.LIST)
            runTask { connect(saved) }
        } else show(Screen.LOGIN)
    }

    override fun onDestroy() {
        super.onDestroy()
        spinAnim?.cancel()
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
        pressable(avatar)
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
            setOnClickListener { hideFlash() }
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
        loginLogo = ImageView(this).apply { setImageResource(R.drawable.ic_mark) }
        col.addView(loginLogo, LinearLayout.LayoutParams(dp(76), dp(76)))
        col.addView(text("GitHub Uploader", 24f, cFg, true).apply { gravity = Gravity.CENTER }, lp(16, 4))
        col.addView(note("পুরো প্রজেক্ট এক ক্লিকে GitHub-এ আপলোড করুন").apply { gravity = Gravity.CENTER }, lp(0, 24))

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = shape(cSubtle, 6, cBorder, 1)
        }
        box.addView(text("Personal access token", 14f, cFg, true), lp(0, 8))
        tokenInput = field("ghp_…", pwd = true, mono = true)
        box.addView(tokenInput, lp(0, 8))
        box.addView(note("অনুমতি: repo, workflow"), lp(0, 2))
        box.addView(text("টোকেন তৈরি করুন ↗", 13f, cBlue).apply {
            setPadding(0, dp(6), 0, dp(6)); isClickable = true
            setOnClickListener { openUrl("https://github.com/settings/tokens/new?scopes=repo,workflow&description=GitHub%20Uploader") }
        }, lp(0, 10))
        box.addView(button("Sign in", Kind.PRIMARY) { signIn() }, lp())
        col.addView(box, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(note("টোকেন শুধু এই ফোনে থাকে।").apply { gravity = Gravity.CENTER }, lp(14))
        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun buildList(): View {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val (sBox, sInput) = searchField("Find a repository…")
        searchInput = sInput
        searchInput.onChange { renderList() }
        top.addView(sBox, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginEnd = dp(10) })
        top.addView(button("New", Kind.PRIMARY, IconView.Type.PLUS) { showCreateDialog() }, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(top, lp(0, 16))

        val head = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        countText = text("Repositories", 14f, cFg, true)
        head.addView(countText, LinearLayout.LayoutParams(0, WRAP, 1f))
        refreshIcon = IconView(this, IconView.Type.REFRESH, cMuted, 20).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = ripple(shape(Color.TRANSPARENT, 20))
            isClickable = true
            setOnClickListener {
                if (!busy) refreshIcon.animate().rotationBy(360f).setDuration(600).start()
                refreshRepos()
            }
        }
        head.addView(refreshIcon, LinearLayout.LayoutParams(WRAP, WRAP))
        col.addView(head, lp(0, 8))

        listBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(1), dp(1), dp(1), dp(1))
            background = shape(cCanvas, 6, cBorder, 1)
        }
        col.addView(listBox, LinearLayout.LayoutParams(MATCH, WRAP))
        return ScrollView(this).apply { isFillViewport = true; addView(col) }
    }

    private fun buildDetail(): ScrollView {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(32))
        }

        // রিপো পরিচিতি
        val nameRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        nameRow.addView(IconView(this, IconView.Type.REPO, cMuted, 22), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        dName = text("", 19f, cFg).apply { setLineSpacing(0f, 1.1f) }
        nameRow.addView(dName, LinearLayout.LayoutParams(0, WRAP, 1f))
        col.addView(nameRow, lp(0, 10))
        dPills = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        col.addView(dPills, lp(0, 4))
        col.addView(text("GitHub-এ খুলুন ↗", 13f, cBlue).apply {
            setPadding(0, dp(6), 0, dp(6)); isClickable = true
            setOnClickListener { cur?.let { openUrl("https://github.com/${it.fullName}") } }
        }, lp(0, 12))

        // ১) প্রজেক্ট ফাইল
        val (srcBox, src) = panel("প্রজেক্ট ফাইল", IconView.Type.FOLDER)
        val zone = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(20), dp(16), dp(20))
            background = shape(cSubtle, 6, cBtnBorder, 1, dashed = true)
        }
        zoneCount = text("—", 32f, cFg, true).apply { gravity = Gravity.CENTER }
        zoneLabel = text("কিছু বাছাই করা হয়নি", 14f, cFg, true).apply { gravity = Gravity.CENTER }
        zoneSub = note("ZIP বা ফোল্ডার বাছাই করুন").apply { gravity = Gravity.CENTER }
        zone.addView(zoneCount, lp()); zone.addView(zoneLabel, lp(2)); zone.addView(zoneSub, lp(6))
        src.addView(zone, lp(0, 12))
        val srcRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        srcRow.addView(button("ZIP ফাইল", Kind.SECONDARY, IconView.Type.ZIP) { pickZipFile() }, half(0, 5))
        srcRow.addView(button("ফোল্ডার", Kind.SECONDARY, IconView.Type.FOLDER) { pickFolderDir() }, half(5, 0))
        src.addView(srcRow, lp())
        col.addView(srcBox, lp(0, 14))

        // ২) Commit
        val (cmBox, cm) = panel("Commit", IconView.Type.COMMIT)
        cm.addView(buildSegment(), lp(0, 10))
        modeDesc = note("").apply { textSize = 13f }
        cm.addView(modeDesc, lp(0, 16))
        cm.addView(text("Commit message", 13.5f, cFg, true), lp(0, 6))
        messageInput = field("Update via GitHub Uploader").apply { setText("Update via GitHub Uploader") }
        cm.addView(messageInput, lp(0, 14))
        cm.addView(button("Commit changes", Kind.PRIMARY, IconView.Type.UPLOAD) { onCommit() }, lp())

        statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
        }
        spin = IconView(this, IconView.Type.REFRESH, cMuted, 16)
        statusRow.addView(spin, LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(8) })
        statusText = text("", 12.5f, cMuted).apply { typeface = Typeface.MONOSPACE }
        statusRow.addView(statusText, LinearLayout.LayoutParams(0, WRAP, 1f))
        cm.addView(statusRow, lp(12))
        col.addView(cmBox, lp(0, 14))

        // Danger Zone (শুধু সব ফাইল ডিলিট)
        val (dzBox, dz) = panel("Danger Zone", IconView.Type.ALERT, cDanger, cDangerBorder)
        dz.addView(note("রিপোর সব ফাইল মুছে যাবে (Git history-তে থাকবে)। একটা খালি .gitkeep থেকে যায়।"), lp(0, 12))
        dz.addView(button("Delete all files", Kind.DANGER, IconView.Type.TRASH) {
            confirm("সব ফাইল ডিলিট?", "রিপোর সব ফাইল মুছে যাবে।", "Delete all files") { deleteAllFiles() }
        }, lp())
        col.addView(dzBox, lp(0, 14))

        // Activity (ভাঁজ করা)
        logChevron = IconView(this, IconView.Type.CHEVRON_RIGHT, cMuted, 18)
        val (logBox, lg) = panel("Activity", IconView.Type.CODE, cFg, cBorder, logChevron)
        logBody = lg
        logBody.visibility = View.GONE
        logBox.getChildAt(0).apply {
            isClickable = true
            setOnClickListener {
                logOpen = !logOpen
                logBody.visibility = if (logOpen) View.VISIBLE else View.GONE
                if (logOpen) enter(logBody, 0, 6)
                logChevron.animate().rotation(if (logOpen) 90f else 0f).setDuration(200).start()
            }
        }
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

    /** স্লাইডিং সেগমেন্ট: যোগ/আপডেট | রিপ্লেস */
    private fun buildSegment(): FrameLayout {
        val seg = FrameLayout(this).apply {
            background = shape(cSubtle, 8, cBorder, 1)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        segIndicator = View(this).apply { background = shape(cBtn, 6, cBtnBorder, 1) }
        seg.addView(segIndicator, FrameLayout.LayoutParams(0, dp(38)))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        segAdd = text("যোগ / আপডেট", 14f, cFg, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { setMode(false) }
        }
        segRep = text("রিপ্লেস", 14f, cMuted, true).apply {
            gravity = Gravity.CENTER
            isClickable = true
            setOnClickListener { setMode(true) }
        }
        row.addView(segAdd, LinearLayout.LayoutParams(0, dp(38), 1f))
        row.addView(segRep, LinearLayout.LayoutParams(0, dp(38), 1f))
        seg.addView(row, FrameLayout.LayoutParams(MATCH, WRAP))
        seg.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val w = (r - l - dp(8)) / 2
            if (w > 0 && segIndicator.layoutParams.width != w) {
                segIndicator.layoutParams.width = w
                segIndicator.requestLayout()
                segIndicator.translationX = if (replaceMode) w.toFloat() else 0f
            }
        }
        return seg
    }

    private fun setMode(replace: Boolean, animate: Boolean = true) {
        replaceMode = replace
        val w = segIndicator.layoutParams.width.toFloat()
        val toX = if (replace) w else 0f
        val gd = segIndicator.background as GradientDrawable
        val toFill = if (replace) cDangerSoft else cBtn
        gd.setStroke(dp(1), if (replace) cDangerBorder else cBtnBorder)
        if (animate) {
            segIndicator.animate().translationX(toX).setDuration(220)
                .setInterpolator(DecelerateInterpolator()).start()
            ValueAnimator.ofObject(ArgbEvaluator(), segFill, toFill).apply {
                duration = 220
                addUpdateListener { gd.setColor(it.animatedValue as Int) }
                start()
            }
        } else {
            segIndicator.translationX = toX
            gd.setColor(toFill)
        }
        segFill = toFill
        segAdd.setTextColor(if (replace) cMuted else cFg)
        segRep.setTextColor(if (replace) cFg else cMuted)
        modeDesc.setTextColor(if (replace) cWarnText else cMuted)
        modeDesc.text = if (replace) "রিপোর পুরোনো সব ফাইল মুছে শুধু বাছাই করা ফাইলগুলো থাকবে।"
        else "নতুন ও বদলানো ফাইল যোগ হবে, বাকি ফাইল যেমন আছে থাকবে।"
        if (animate) enter(modeDesc, 0, 4)
    }

    // ---------- স্ক্রিন বদল ও রেন্ডার ----------
    private fun show(s: Screen) {
        val previous = screen
        screen = s
        val target: View = when (s) {
            Screen.LOGIN -> loginScreen
            Screen.LIST -> listScreen
            Screen.DETAIL -> detailScreen
        }
        listOf(loginScreen, listScreen, detailScreen).forEach {
            it.visibility = if (it === target) View.VISIBLE else View.GONE
        }
        barBack.visibility = if (s == Screen.DETAIL) View.VISIBLE else View.GONE
        barLogo.visibility = if (s == Screen.DETAIL) View.GONE else View.VISIBLE
        avatar.visibility = if (s == Screen.LOGIN) View.GONE else View.VISIBLE
        barTitle.text = if (s == Screen.DETAIL) (cur?.name ?: "") else "GitHub Uploader"

        target.alpha = 0f
        target.translationX = dp(if (s == Screen.DETAIL) 28 else if (previous == Screen.DETAIL) -28 else 0).toFloat()
        target.animate().alpha(1f).translationX(0f).setDuration(240)
            .setInterpolator(DecelerateInterpolator()).start()

        if (s == Screen.LIST) renderList(animate = previous != Screen.DETAIL)
        if (s == Screen.LOGIN) {
            loginLogo.scaleX = 0.6f; loginLogo.scaleY = 0.6f
            loginLogo.animate().scaleX(1f).scaleY(1f).setDuration(520)
                .setInterpolator(OvershootInterpolator(2.2f)).start()
        }
    }

    private fun renderList(animate: Boolean = false) {
        listBox.removeAllViews()
        val q = searchInput.text.toString().trim().lowercase()
        val shown = repos.filter { q.isEmpty() || it.fullName.lowercase().contains(q) }
        countText.text = "Repositories  ·  ${shown.size}"
        if (shown.isEmpty()) {
            val msg = when {
                busy && repos.isEmpty() -> "লোড হচ্ছে…"
                repos.isEmpty() -> "কোনো রিপোজিটরি নেই। New চেপে নতুন বানান।"
                else -> "কিছু পাওয়া যায়নি"
            }
            listBox.addView(text(msg, 13.5f, cMuted).apply {
                gravity = Gravity.CENTER; setPadding(dp(16), dp(32), dp(16), dp(32))
            })
            return
        }
        shown.forEachIndexed { i, r ->
            if (i > 0) listBox.addView(divider(), LinearLayout.LayoutParams(MATCH, dp(1)))
            val row = repoRow(r)
            listBox.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))
            if (animate) enter(row, minOf(i * 35L, 350L), 10)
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
        val parts = r.fullName.split('/', limit = 2)
        val sb = SpannableStringBuilder()
        val flag = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        if (parts.size == 2) {
            sb.append(parts[0]).append(" / ")
            sb.setSpan(ForegroundColorSpan(cMuted), 0, sb.length, flag)
            val st = sb.length
            sb.append(parts[1])
            sb.setSpan(ForegroundColorSpan(cFg), st, sb.length, flag)
            sb.setSpan(StyleSpan(Typeface.BOLD), st, sb.length, flag)
        } else {
            sb.append(r.fullName)
            sb.setSpan(ForegroundColorSpan(cFg), 0, sb.length, flag)
        }
        dName.text = sb
        dPills.removeAllViews()
        dPills.addView(visibilityPill(r), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(10) })
        dPills.addView(IconView(this, IconView.Type.BRANCH, cMuted, 14), LinearLayout.LayoutParams(WRAP, WRAP).apply { marginEnd = dp(4) })
        dPills.addView(text(r.branch, 12.5f, cMuted))
        show(Screen.DETAIL)
        detailScreen.scrollTo(0, 0)
    }

    private fun fmtSize(b: Long): String = when {
        b >= 1024L * 1024 -> String.format("%.1f MB", b / 1048576.0)
        b >= 1024 -> String.format("%.0f KB", b / 1024.0)
        else -> "$b B"
    }

    private fun renderSource(name: String) {
        val n = files.size
        ValueAnimator.ofInt(0, n).apply {
            duration = 500
            addUpdateListener { zoneCount.text = (it.animatedValue as Int).toString() }
            start()
        }
        zoneCount.scaleX = 0.8f; zoneCount.scaleY = 0.8f
        zoneCount.animate().scaleX(1f).scaleY(1f).setDuration(400).setInterpolator(OvershootInterpolator(2f)).start()
        zoneLabel.text = "টি ফাইল প্রস্তুত"
        zoneSub.text = "$name\nমোট ${fmtSize(files.sumOf { it.size })}"
    }

    private fun resetSource() {
        files = emptyList()
        zoneCount.text = "—"
        zoneLabel.text = "কিছু বাছাই করা হয়নি"
        zoneSub.text = "ZIP বা ফোল্ডার বাছাই করুন"
    }

    // ---------- বার্তা / লগ ----------
    private fun hideFlash() {
        val id = flashSeq
        flashBox.animate().alpha(0f).setDuration(200).withEndAction {
            if (id == flashSeq) flashBox.visibility = View.GONE
        }.start()
    }

    private fun flash(level: Level, msg: String) {
        val bg: Int
        val border: Int
        val tint: Int
        val icon: IconView.Type
        when (level) {
            Level.OK -> {
                bg = Color.parseColor("#0F2A1A"); border = Color.parseColor("#1F6F3A")
                tint = cOkText; icon = IconView.Type.CHECK_CIRCLE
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
        val id = ++flashSeq
        flashBox.animate().cancel()
        flashBox.background = shape(bg, 6, border, 1)
        flashIcon.type = icon
        flashIcon.tint = tint
        flashText.text = msg
        flashBox.visibility = View.VISIBLE
        flashBox.alpha = 0f
        flashBox.translationY = -dp(10).toFloat()
        flashBox.animate().alpha(1f).translationY(0f).setDuration(240).start()
        flashIcon.scaleX = 0.3f; flashIcon.scaleY = 0.3f
        flashIcon.animate().scaleX(1f).scaleY(1f).setDuration(380).setInterpolator(OvershootInterpolator(2.5f)).start()
        if (level == Level.OK) main.postDelayed({ if (id == flashSeq) hideFlash() }, 5000)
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
        spinAnim?.cancel()
        if (b) {
            progressBar.isIndeterminate = true
            progressBar.visibility = View.VISIBLE
            statusText.text = "কাজ চলছে…"
            statusRow.visibility = View.VISIBLE
            spinAnim = ObjectAnimator.ofFloat(spin, View.ROTATION, 0f, 360f).apply {
                duration = 900
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                start()
            }
        } else {
            progressBar.visibility = View.INVISIBLE
            statusRow.visibility = View.GONE
        }
    }

    private fun setProgress(n: Int, total: Int) {
        if (progressBar.isIndeterminate) progressBar.isIndeterminate = false
        progressBar.progress = n * 95 / total
        statusText.text = "$n / $total ফাইল আপলোড হয়েছে"
    }

    /** block ব্যাকগ্রাউন্ড থ্রেডে চলে; UI বদলাতে ui { } ব্যবহার করুন। */
    private fun runTask(block: () -> Unit) {
        if (busy) return
        setBusy(true)
        Thread {
            try {
                block()
            } catch (e: Exception) {
                val m = e.message ?: e.toString()
                ui {
                    fail(m)
                    if (m.contains("workflow", true)) {
                        warn("টোকেনে workflow অনুমতি নেই। .github/workflows পাঠাতে হলে টোকেনে workflow টিক দিন।")
                    }
                }
            } finally {
                ui { setBusy(false); if (screen == Screen.LIST) renderList() }
            }
        }.start()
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
        box.scaleX = 0.92f; box.scaleY = 0.92f; box.alpha = 0f
        box.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200)
            .setInterpolator(DecelerateInterpolator()).start()
        return okBtn
    }

    private fun confirm(title: String, msg: String, okText: String, onOk: () -> Unit) {
        dialog(title, note(msg).apply { textSize = 14f }, okText, Kind.DANGER_SOLID, onOk)
    }

    private fun showCreateDialog() {
        if (busy) return
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val name = field("রিপোর নাম")
        val priv = android.widget.CheckBox(this).apply {
            text = "প্রাইভেট রিপো"; isChecked = true; setTextColor(cFg)
            buttonTintList = ColorStateList.valueOf(cGreenBorder)
        }
        box.addView(name, lp(0, 8)); box.addView(priv, lp())
        dialog("নতুন রিপোজিটরি", box, "Create repository") {
            val n = name.text.toString().trim()
            if (n.isNotEmpty()) createRepo(n, priv.isChecked)
        }
    }

    private fun showAccountDialog() {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val av = text(me.take(1).uppercase(), 16f, cFg, true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL; setColor(cBtn); setStroke(dp(1), cBtnBorder)
            }
        }
        row.addView(av, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(12) })
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        c.addView(note("Signed in as"), lp())
        c.addView(text(me, 16f, cFg, true), lp(2))
        row.addView(c, LinearLayout.LayoutParams(0, WRAP, 1f))
        dialog("অ্যাকাউন্ট", row, "Sign out", Kind.DANGER_SOLID) { signOut() }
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
                ui { statusText.text = "ZIP পড়া হচ্ছে…" }
                val list = Sources.fromZip(applicationContext, uri)
                ui { files = list; renderSource("ZIP: ${uri.lastPathSegment}"); ok("${list.size}টি ফাইল পাওয়া গেছে") }
            }
            2 -> {
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
                runTask {
                    ui { statusText.text = "ফোল্ডার স্ক্যান হচ্ছে…" }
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
            prefs.edit().putString("token", t).apply()
            ui { tokenInput.setText("") }
        }
    }

    private fun signOut() {
        if (busy) return
        prefs.edit().remove("token").apply()
        client = null; me = ""; repos = emptyList(); cur = null
        resetSource()
        flashSeq++
        flashBox.visibility = View.GONE
        show(Screen.LOGIN)
    }

    private fun refreshRepos() {
        runTask {
            val list = client!!.repos()
            ui { repos = list; renderList(animate = true); ok("তালিকা হালনাগাদ হয়েছে") }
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
        val list = all.filter {
            val okSize = it.size <= Sources.MAX_SIZE
            if (!okSize) ui { warn("বড় ফাইল বাদ: ${it.path}") }
            okSize
        }
        if (list.isEmpty()) throw GitHubException("আপলোড করার মতো ফাইল নেই")
        ui { log("শুরু: ${r.fullName} (${list.size}টি ফাইল)") }

        var head = c.head(r)
        if (head == null) {
            c.initEmpty(r)
            head = c.head(r) ?: throw GitHubException("খালি রিপো ইনিশিয়ালাইজ করা যায়নি")
        }

        val done = AtomicInteger(0)
        val futures = list.map { f ->
            pool.submit(Callable {
                val sha = c.createBlob(r, f.read())
                val n = done.incrementAndGet()
                ui { setProgress(n, list.size) }
                TreeEntry(f.path, sha)
            })
        }
        val entries = try {
            futures.map { it.get() }
        } catch (e: ExecutionException) {
            futures.forEach { it.cancel(true) }
            throw (e.cause as? Exception) ?: e
        }
        ui { statusText.text = "Commit তৈরি হচ্ছে…" }
        c.commit(r, head, if (replace) null else head.treeSha, entries, msg)
        ui { ok("${if (replace) "রিপ্লেস" else "আপলোড"} সম্পন্ন: github.com/${r.fullName}") }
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
}
