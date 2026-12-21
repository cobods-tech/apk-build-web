package com.cobods.gl

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.BinaryBitmap
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.integration.android.IntentIntegrator
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** GeckoView browser with a blue speed-dial home and compact tab/address toolbars. */
class UnifiedBrowserActivity : Activity() {
    private data class BrowserTab(var url: String = "", var label: String = "主页")
    private data class Shortcut(val mark: String, val title: String, val url: String)

    private lateinit var browserView: GeckoView
    private lateinit var session: GeckoSession
    private lateinit var address: EditText
    private lateinit var homePanel: ScrollView
    private lateinit var contentFrame: FrameLayout
    private lateinit var tabTitle: TextView
    private lateinit var tabCount: View
    private val tabs = mutableListOf(BrowserTab())
    private var activeTab = 0
    private val blue = Color.WHITE
    private val iconColor = Color.rgb(75, 81, 89)
    private val imagePickerRequest = 9101
    private val white = Color.WHITE
    private val homeShortcuts = listOf(
        Shortcut("G", "Google", "https://www.google.com/"),
        Shortcut("GH", "github", "https://github.com/"),
        Shortcut("A", "Apple", "https://www.apple.com/"),
        Shortcut("N", "Netflix", "https://www.netflix.com/"),
        Shortcut("翻", "翻译", "https://translate.google.com/"),
        Shortcut("Y", "YouTube", "https://www.youtube.com/"),
        Shortcut("网", "网易", "https://www.163.com/"),
        Shortcut("R", "rancho", "https://rancho.mcwy.net/"),
        Shortcut("APK", "APKMirror", "https://www.apkmirror.com/"),
        Shortcut("S", "搜索", "https://www.google.com/"),
        Shortcut("D", "DeepSeek", "https://chat.deepseek.com/"),
        Shortcut("U", "Uptodown", "https://www.uptodown.com/"),
        Shortcut("L", "LuCI", "https://openwrt.org/"),
        Shortcut("AS", "ASUS", "https://www.asus.com/"),
        Shortcut("V", "Venice", "https://venice.ai/"),
        Shortcut("M", "MDN", "https://developer.mozilla.org/")
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildUi()
        attachBrowser()
        val initial = intent.getStringExtra("url").orEmpty()
        if (initial.isNotBlank()) navigate(initial) else showHome()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int): GradientDrawable =
        GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    private fun label(text: String, size: Float, color: Int = white, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            if (bold) setTypeface(typeface, Typeface.BOLD)
            includeFontPadding = false
        }

    /** Minimal rounded-line toolbar glyphs; avoids platform-dependent text symbols. */
    private inner class ToolbarIcon(private val glyph: String) : View(this@UnifiedBrowserActivity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = iconColor
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val side = minOf(width, height).toFloat()
            val save = canvas.save()
            canvas.translate((width - side) / 2f, (height - side) / 2f)
            canvas.scale(side / 24f, side / 24f)
            when (glyph) {
                "search" -> {
                    canvas.drawCircle(10.5f, 10.5f, 6.2f, paint)
                    canvas.drawLine(15.2f, 15.2f, 21f, 21f, paint)
                }
                "scan" -> {
                    canvas.drawLine(4f, 9f, 4f, 4f, paint); canvas.drawLine(4f, 4f, 9f, 4f, paint)
                    canvas.drawLine(15f, 4f, 20f, 4f, paint); canvas.drawLine(20f, 4f, 20f, 9f, paint)
                    canvas.drawLine(4f, 15f, 4f, 20f, paint); canvas.drawLine(4f, 20f, 9f, 20f, paint)
                    canvas.drawLine(15f, 20f, 20f, 20f, paint); canvas.drawLine(20f, 15f, 20f, 20f, paint)
                    canvas.drawRect(9f, 9f, 15f, 15f, paint)
                    canvas.drawCircle(12f, 12f, 1f, paint)
                }
                "home" -> {
                    val p = Path().apply { moveTo(3f, 11f); lineTo(12f, 3.5f); lineTo(21f, 11f); lineTo(19f, 11f); lineTo(19f, 20f); lineTo(5f, 20f); lineTo(5f, 11f); close() }
                    canvas.drawPath(p, paint); canvas.drawRoundRect(RectF(10f, 13f, 14f, 20f), 1f, 1f, paint)
                }
                "tabs" -> {
                    canvas.drawRoundRect(RectF(3f, 5f, 17f, 19f), 2.5f, 2.5f, paint)
                    canvas.drawRoundRect(RectF(7f, 3f, 21f, 17f), 2.5f, 2.5f, paint)
                }
                "menu" -> for (y in listOf(6f, 12f, 18f)) canvas.drawLine(4f, y, 20f, y, paint)
                "shield" -> { canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 5f, 5f, paint); canvas.drawLine(8f, 12f, 11f, 15f, paint); canvas.drawLine(11f, 15f, 16f, 9f, paint) }
                "refresh" -> { canvas.drawArc(RectF(4f, 4f, 20f, 20f), 35f, 285f, false, paint); canvas.drawLine(17f, 3.5f, 20f, 8f, paint); canvas.drawLine(20f, 8f, 15f, 8f, paint) }
                "shield" -> { canvas.drawRoundRect(RectF(4f, 3f, 20f, 21f), 5f, 5f, paint); canvas.drawLine(8f, 12f, 11f, 15f, paint); canvas.drawLine(11f, 15f, 16f, 9f, paint) }
                "refresh" -> { canvas.drawArc(RectF(4f, 4f, 20f, 20f), 35f, 285f, false, paint); canvas.drawLine(17f, 3.5f, 20f, 8f, paint); canvas.drawLine(20f, 8f, 15f, 8f, paint) }
                "close" -> { canvas.drawLine(6f, 6f, 18f, 18f, paint); canvas.drawLine(18f, 6f, 6f, 18f, paint) }
                "add" -> { canvas.drawLine(12f, 4f, 12f, 20f, paint); canvas.drawLine(4f, 12f, 20f, 12f, paint) }
            }
            canvas.restoreToCount(save)
        }
    }

    private fun icon(glyph: String, size: Int, onClick: (() -> Unit)? = null): View =
        ToolbarIcon(glyph).apply {
            if (onClick != null) setOnClickListener { onClick() }
            isClickable = onClick != null
            isFocusable = onClick != null
            contentDescription = glyph
            layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        }

    private fun buildUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.WHITE)
        }

        // Top tab strip: active tab, close, and new-tab controls.
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setBackgroundColor(blue)
        }
        tabTitle = label("主页", 13f)
        tabTitle.gravity = Gravity.CENTER_VERTICAL
        tabBar.addView(tabTitle, LinearLayout.LayoutParams(0, dp(42), 1f))
        val closeTab = icon("close", 22) { closeCurrentTab() }
        tabBar.addView(closeTab, LinearLayout.LayoutParams(dp(40), dp(40)))
        val divider = View(this).apply { setBackgroundColor(0x557FFFFFFF.toInt()) }
        tabBar.addView(divider, LinearLayout.LayoutParams(dp(1), dp(28)))
        val addTab = icon("add", 22) { addTab() }
        tabBar.addView(addTab, LinearLayout.LayoutParams(dp(42), dp(40)))
        tabBar.visibility = View.GONE
        root.addView(tabBar, LinearLayout.LayoutParams(-1, dp(0)))

        contentFrame = FrameLayout(this).apply { setBackgroundColor(blue) }
        browserView = GeckoView(this)
        contentFrame.addView(browserView, FrameLayout.LayoutParams(-1, -1))
        homePanel = buildHomePanel()
        contentFrame.addView(homePanel, FrameLayout.LayoutParams(-1, -1))
        root.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        // Compact minimalist toolbar: narrow address field, home, tab count and menu.
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(4), dp(10), dp(4)); setBackgroundColor(Color.WHITE) }
        val addressGroup = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(7), 0, dp(5), 0); background = rounded(0xFFF1F2F4.toInt(), 22) }
        val shield = ToolbarIcon("shield")
        addressGroup.addView(shield, LinearLayout.LayoutParams(dp(22), dp(34)))
        address = EditText(this).apply { hint = "搜索或输入网址"; textSize = 11f; setSingleLine(true); setTextColor(Color.DKGRAY); setHintTextColor(0xFF9298A1.toInt()); setPadding(dp(4), 0, dp(2), 0); background = null; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }
        addressGroup.addView(address, LinearLayout.LayoutParams(0, dp(36), 1f))
        val refresh = ToolbarIcon("refresh").apply { setOnClickListener { reload() } }
        addressGroup.addView(refresh, LinearLayout.LayoutParams(dp(24), dp(34)))
        bottom.addView(addressGroup, LinearLayout.LayoutParams(0, dp(36), 0.34f))
        val home = ToolbarIcon("home").apply { setOnClickListener { showHome() } }
        bottom.addView(home, LinearLayout.LayoutParams(0, dp(36), 0.22f))
        val tabButton = FrameLayout(this)
        val tabGlyph = ToolbarIcon("tabs")
        tabButton.addView(tabGlyph, FrameLayout.LayoutParams(-1, -1))
        tabCount = TextView(this).apply { text = "1"; textSize = 9f; setTextColor(Color.DKGRAY); gravity = Gravity.CENTER; background = rounded(0xFFE5E7EA.toInt(), 7); setTypeface(typeface, Typeface.BOLD) }
        tabButton.addView(tabCount, FrameLayout.LayoutParams(dp(17), dp(17), Gravity.TOP or Gravity.END))
        tabButton.setOnClickListener { showTabPicker() }
        bottom.addView(tabButton, LinearLayout.LayoutParams(0, dp(36), 0.22f))
        val menu = ToolbarIcon("menu").apply { setOnClickListener { showBrowserMenu(this) } }
        bottom.addView(menu, LinearLayout.LayoutParams(0, dp(36), 0.22f))
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(44)))

        setContentView(root)
        address.setOnEditorActionListener { _, _, _ -> submitAddress(); true }
        shield.setOnClickListener { submitAddress() }
        updateTabChrome()
    }

    private fun buildHomePanel(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(blue)
            isFillViewport = true
        }
        val grid = GridLayout(this).apply {
            columnCount = 7
            alignmentMode = GridLayout.ALIGN_BOUNDS
            useDefaultMargins = false
            setPadding(dp(14), dp(20), dp(14), dp(24))
        }
        homeShortcuts.forEach { shortcut ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(1), dp(7), dp(1), dp(7))
                isClickable = true
                isFocusable = true
                setOnClickListener { navigate(shortcut.url) }
            }
            val mark = label(shortcut.mark, if (shortcut.mark.length > 2) 15f else 21f, white)
            cell.addView(mark, LinearLayout.LayoutParams(-1, dp(39)))
            val title = label(shortcut.title, 10f, 0xFFF1F7FD.toInt())
            title.maxLines = 1
            title.ellipsize = android.text.TextUtils.TruncateAt.END
            cell.addView(title, LinearLayout.LayoutParams(-1, dp(28)))
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(70)
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            }
            grid.addView(cell, lp)
        }
        scroll.addView(grid, android.view.ViewGroup.LayoutParams(-1, -2))
        return scroll
    }

    private fun attachBrowser() {
        session = GeckoBrowserCore.acquireSession(this)
        browserView.setSession(session)
    }

    private fun normalizeInput(raw: String): String? {
        val value = raw.trim()
        if (value.isEmpty()) return null
        if (value.startsWith("http://", true) || value.startsWith("https://", true)) {
            return BrowserCore.normalizeHttpUrl(value)
        }
        if (!value.contains(" ") && value.contains(".")) return BrowserCore.normalizeHttpUrl("https://$value")
        return "https://www.google.com/search?q=" + android.net.Uri.encode(value)
    }

    private fun navigate(raw: String) {
        val url = normalizeInput(raw) ?: run { toast("网址无效"); return }
        tabs[activeTab].url = url
        tabs[activeTab].label = android.net.Uri.parse(url).host?.removePrefix("www.") ?: "网页"
        address.setText(url)
        homePanel.visibility = View.GONE
        browserView.visibility = View.VISIBLE
        session.loadUri(url)
        updateTabChrome()
    }

    private fun showHome() {
        tabs[activeTab].url = ""
        tabs[activeTab].label = "主页"
        address.setText("")
        browserView.visibility = View.GONE
        homePanel.visibility = View.VISIBLE
        updateTabChrome()
    }

    private fun submitAddress() = navigate(address.text.toString())

    private fun addTab() {
        tabs.add(BrowserTab())
        activeTab = tabs.lastIndex
        showHome()
        updateTabChrome()
    }

    private fun closeCurrentTab() {
        if (tabs.size == 1) {
            showHome()
            return
        }
        tabs.removeAt(activeTab)
        activeTab = (activeTab - 1).coerceAtLeast(0)
        restoreActiveTab()
    }

    private fun restoreActiveTab() {
        val tab = tabs[activeTab]
        if (tab.url.isBlank()) showHome() else navigate(tab.url)
        updateTabChrome()
    }

    private fun updateTabChrome() {
        if (!::tabTitle.isInitialized || !::tabCount.isInitialized) return
        tabTitle.text = tabs[activeTab].label
        (tabCount as? TextView)?.text = tabs.size.toString()
        address.hint = if (tabs[activeTab].url.isBlank()) "搜索或输入网址" else android.net.Uri.parse(tabs[activeTab].url).host ?: "网址"
    }

    private fun showTabPicker() {
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(14), dp(16), dp(12)); background = rounded(Color.WHITE, 24) }
        val title = TextView(this).apply { text = "标签页 · " + tabs.size; textSize = 17f; setTextColor(Color.DKGRAY); gravity = Gravity.CENTER_VERTICAL }
        panel.addView(title, LinearLayout.LayoutParams(-1, dp(42)))
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this); scroll.addView(list); panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        tabs.forEachIndexed { index, tab ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(8), dp(5), dp(4), dp(5)); background = rounded(if (index == activeTab) 0xFFF0F1F3.toInt() else Color.WHITE, 12) }
            val favicon = TextView(this).apply { text = (android.net.Uri.parse(tab.url).host?.firstOrNull()?.toString() ?: "G").uppercase(); gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); background = rounded(0xFFE7E9EC.toInt(), 9) }
            row.addView(favicon, LinearLayout.LayoutParams(dp(36), dp(36)))
            val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, dp(4), 0) }
            info.addView(TextView(this).apply { text = tab.label; textSize = 13f; setTextColor(Color.DKGRAY) })
            info.addView(TextView(this).apply { text = tab.url.ifBlank { "新标签页" }; textSize = 10f; setTextColor(0xFF888E96.toInt()); maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
            row.setOnClickListener { activeTab = index; restoreActiveTab(); dialog.dismiss() }
            row.addView(TextView(this).apply { text = "×"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(0xFF888E96.toInt()); setOnClickListener { closeTabAt(index); dialog.dismiss() } }, LinearLayout.LayoutParams(dp(38), dp(42)))
            list.addView(row, LinearLayout.LayoutParams(-1, dp(56)).apply { bottomMargin = dp(4) })
        }
        val add = TextView(this).apply { text = "+"; textSize = 28f; gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); setOnClickListener { dialog.dismiss(); addTab() } }
        list.addView(add, LinearLayout.LayoutParams(-1, dp(48)))
        val quickScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.forEachIndexed { index, tab ->
            quick.addView(TextView(this).apply { text = (if (index == activeTab) "● " else "") + tab.label + "  ×"; textSize = 11f; gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); setPadding(dp(12), 0, dp(12), 0); background = rounded(0xFFF1F2F4.toInt(), 16); setOnClickListener { activeTab = index; restoreActiveTab(); dialog.dismiss() } }, LinearLayout.LayoutParams(-2, dp(34)).apply { rightMargin = dp(6) })
        }
        quick.addView(TextView(this).apply { text = "+"; textSize = 22f; gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); setOnClickListener { dialog.dismiss(); addTab() } }, LinearLayout.LayoutParams(dp(36), dp(34)))
        quickScroll.addView(quick); panel.addView(quickScroll, LinearLayout.LayoutParams(-1, dp(42)))
        dialog.setContentView(panel); dialog.show(); dialog.window?.setBackgroundDrawableResource(android.R.color.transparent); dialog.window?.setLayout(-1, (resources.displayMetrics.heightPixels * 0.82f).toInt()); dialog.window?.setGravity(Gravity.BOTTOM)
    }

    private fun closeTabAt(index: Int) {
        if (index !in tabs.indices) return
        if (tabs.size == 1) { tabs[0] = BrowserTab(); activeTab = 0; showHome(); return }
        tabs.removeAt(index); if (activeTab >= tabs.size) activeTab = tabs.lastIndex else if (index < activeTab) activeTab--; restoreActiveTab()
    }
    private fun showBrowserMenu(anchor: View) {
        val options = arrayOf("书签", "历史", "下载", "隐身", "清除数据", "分享", "添加书签", "电脑模式", "工具箱", "设置", "页内查找", "保存", "离线页面", "翻译", "源码", "全屏", "有图模式", "资源嗅探", "浏览器标识", "网络日志")
        val symbols = arrayOf("☆", "◷", "↓", "◉", "⌫", "↗", "+", "▣", "⌘", "⚙", "⌕", "▤", "▱", "文", "</>", "⛶", "▧", "♫", "◎", "⌁")
        var page = 0; var startX = 0f
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(14), dp(14), dp(10)); background = rounded(Color.WHITE, 24) }
        val grid = GridLayout(this).apply { columnCount = 5; rowCount = 2 }
        val dots = TextView(this).apply { text = "●   ○"; gravity = Gravity.CENTER; setTextColor(0xFF858B94.toInt()) }
        panel.addView(grid, LinearLayout.LayoutParams(-1, 0, 1f)); panel.addView(dots, LinearLayout.LayoutParams(-1, dp(32)))
        fun drawPage() {
            grid.removeAllViews()
            for (i in 0 until 10) {
                val n = page * 10 + i
                val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setOnClickListener { runMenuAction(n); dialog.dismiss() } }
                cell.addView(TextView(this).apply { text = symbols[n]; textSize = 23f; gravity = Gravity.CENTER; setTextColor(Color.rgb(55,60,67)) }, LinearLayout.LayoutParams(-1, dp(42)))
                cell.addView(TextView(this).apply { text = options[n]; textSize = 10f; gravity = Gravity.CENTER; setTextColor(Color.rgb(70,75,82)); maxLines = 1 }, LinearLayout.LayoutParams(-1, dp(24)))
                grid.addView(cell, GridLayout.LayoutParams().apply { width = 0; height = dp(82); columnSpec = GridLayout.spec(i % 5, 1f); rowSpec = GridLayout.spec(i / 5) })
            }
            dots.text = if (page == 0) "●   ○" else "○   ●"
        }
        grid.setOnTouchListener { _, event -> if (event.action == MotionEvent.ACTION_DOWN) { startX = event.x; true } else if (event.action == MotionEvent.ACTION_UP) { val delta = event.x - startX; if (kotlin.math.abs(delta) > dp(45)) { page = if (delta < 0) 1 else 0; drawPage() }; true } else true }
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.END }
        bottom.addView(TextView(this).apply { text = "⏻"; textSize = 21f; gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); setOnClickListener { finishAffinity() } }, LinearLayout.LayoutParams(dp(40), dp(38)))
        bottom.addView(TextView(this).apply { text = "⌄"; textSize = 25f; gravity = Gravity.CENTER; setTextColor(Color.DKGRAY); setOnClickListener { dialog.dismiss() } }, LinearLayout.LayoutParams(dp(40), dp(38)))
        panel.addView(bottom, LinearLayout.LayoutParams(-1, dp(38)))
        drawPage(); dialog.setContentView(panel); dialog.show(); dialog.window?.setBackgroundDrawableResource(android.R.color.transparent); dialog.window?.setLayout(-1, (resources.displayMetrics.heightPixels * 0.46f).toInt()); dialog.window?.setGravity(Gravity.BOTTOM)
    }

    private fun runMenuAction(index: Int) {
        when (index) {
            4 -> confirmReset()
            5 -> { val url = tabs[activeTab].url; if (url.isNotBlank()) startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }, "分享网页")) else toast("当前没有网页") }
            8 -> launchScanner()
            13 -> { val url = tabs[activeTab].url; if (url.isNotBlank()) navigate("https://translate.google.com/translate?sl=auto&tl=zh-CN&u=" + android.net.Uri.encode(url)) else toast("当前没有网页") }
            14 -> { val url = tabs[activeTab].url; if (url.isNotBlank()) { addTab(); navigate("view-source:" + url) } else toast("当前没有网页") }
            15 -> toggleFullscreen()
            else -> toast(optionsMessage(index))
        }
    }

    private fun optionsMessage(index: Int): String = when (index) { 0 -> "书签功能待接入"; 1 -> "历史记录待接入"; 2 -> "下载管理待接入"; 3 -> "隐身模式待接入"; 6 -> "添加书签待接入"; 7 -> "电脑模式待接入"; 9 -> "设置待接入"; 10 -> "页内查找待接入"; 11 -> "网页快照待接入"; 12 -> "离线页面待接入"; 16 -> "有图模式待接入"; 17 -> "资源嗅探待接入"; 18 -> "浏览器标识待接入"; else -> "网络日志待接入" }

    private fun toggleFullscreen() {
        @Suppress("DEPRECATION")
        val current = window.decorView.systemUiVisibility
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = if (current and View.SYSTEM_UI_FLAG_FULLSCREEN != 0) View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION else View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
    }
    private fun goBack() { try { session.goBack() } catch (_: Exception) { toast("没有可返回的页面") } }
    private fun goForward() { try { session.goForward() } catch (_: Exception) { toast("没有可前进的页面") } }
    private fun reload() { try { session.reload() } catch (_: Exception) { } }

    private fun launchScanner() {
        AlertDialog.Builder(this).setTitle("二维码识别")
            .setItems(arrayOf("打开相机扫码", "从本地图片识别")) { _, which ->
                if (which == 0) launchCameraScanner() else launchImagePicker()
            }.show()
    }

    private fun launchCameraScanner() {
        try {
            IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt("扫描二维码").setBeepEnabled(false).setOrientationLocked(true).initiateScan()
        } catch (_: Exception) { toast("扫码启动失败") }
    }

    private fun launchImagePicker() {
        try {
            val pick = Intent(Intent.ACTION_GET_CONTENT).apply {
                type = "image/*"
                addCategory(Intent.CATEGORY_OPENABLE)
            }
            startActivityForResult(Intent.createChooser(pick, "选择包含二维码的图片"), imagePickerRequest)
        } catch (_: Exception) { toast("无法打开本地图片") }
    }

    private fun decodeQrFromImage(uri: android.net.Uri) {
        try {
            val bitmap = contentResolver.openInputStream(uri)?.use { stream ->
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val maxSide = maxOf(bounds.outWidth, bounds.outHeight)
                val sample = if (maxSide > 2048) kotlin.math.ceil(maxSide / 2048.0).toInt().coerceAtLeast(1) else 1
                BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: throw IllegalStateException("无法读取图片")
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val source = RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            val result = try {
                MultiFormatReader().decode(BinaryBitmap(HybridBinarizer(source))).text
            } finally { bitmap.recycle() }
            handleQrContents(result)
        } catch (_: Exception) {
            toast("图片中未识别到清晰的二维码")
        }
    }

    private fun handleQrContents(raw: String) {
        val contents = raw.trim()
        if (contents.isBlank()) return
        val url = normalizeInput(contents)
        if (url != null && (contents.startsWith("http", true) || (!contents.contains(" ") && contents.contains(".")))) {
            navigate(url)
        } else {
            AlertDialog.Builder(this).setTitle("扫码结果").setMessage(contents)
                .setNegativeButton("关闭", null)
                .setPositiveButton("复制") { _, _ ->
                    val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("二维码内容", contents))
                    toast("已复制")
                }.show()
        }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == imagePickerRequest) {
            if (resultCode == RESULT_OK && data?.data != null) decodeQrFromImage(data.data!!)
            return
        }
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            result.contents?.let { handleQrContents(it) }
        } else super.onActivityResult(requestCode, resultCode, data)
    }

    private fun confirmDestroy() {
        AlertDialog.Builder(this).setTitle("销毁浏览器")
            .setMessage("关闭当前网页会话并释放页面资源。Cookie 和网站登录状态会保留。")
            .setNegativeButton("取消", null)
            .setPositiveButton("销毁") { _, _ ->
                try { browserView.releaseSession() } catch (_: Exception) { }
                GeckoBrowserCore.destroySession()
                toast("浏览器会话已销毁")
                finish()
            }.show()
    }

    private fun confirmReset() {
        AlertDialog.Builder(this).setTitle("恢复浏览器初始状态")
            .setMessage("将关闭网页并清除 Cookie、网站登录状态、缓存、站点存储和网站权限。GL 机场账户及采集数据不会受影响。")
            .setNegativeButton("取消", null)
            .setPositiveButton("确认重置") { _, _ ->
                try { browserView.releaseSession() } catch (_: Exception) { }
                GeckoBrowserCore.resetAllData(this) { success ->
                    if (isFinishing || isDestroyed) return@resetAllData
                    attachBrowser()
                    tabs.clear()
                    tabs.add(BrowserTab())
                    activeTab = 0
                    showHome()
                    toast(if (success) "浏览器已恢复初始状态" else "清理未完全成功，请重试")
                }
            }.show()
    }

    override fun onStart() {
        super.onStart()
        try { GeckoBrowserCore.currentSession()?.setActive(true) } catch (_: Exception) { }
    }

    override fun onStop() {
        try { GeckoBrowserCore.currentSession()?.setActive(false) } catch (_: Exception) { }
        super.onStop()
    }

    override fun onDestroy() {
        try { browserView.releaseSession() } catch (_: Exception) { }
        super.onDestroy()
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (homePanel.visibility == View.VISIBLE) {
            super.onBackPressed()
        } else {
            try { session.goBack() } catch (_: Exception) { showHome() }
        }
    }
}
