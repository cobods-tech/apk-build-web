package com.cobods.gl

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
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
    private lateinit var tabCount: TextView
    private val tabs = mutableListOf(BrowserTab())
    private var activeTab = 0
    private val blue = Color.rgb(43, 121, 199)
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

    private fun buildUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(blue)
        }

        // Top tab strip: active tab, close, and new-tab controls.
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setBackgroundColor(blue)
        }
        tabTitle = label("◎   主页", 13f)
        tabTitle.gravity = Gravity.CENTER_VERTICAL
        tabBar.addView(tabTitle, LinearLayout.LayoutParams(0, dp(42), 1f))
        val closeTab = label("×", 31f)
        closeTab.setOnClickListener { closeCurrentTab() }
        tabBar.addView(closeTab, LinearLayout.LayoutParams(dp(48), dp(42)))
        val divider = View(this).apply { setBackgroundColor(0x557FFFFFFF.toInt()) }
        tabBar.addView(divider, LinearLayout.LayoutParams(dp(1), dp(34)))
        val addTab = label("+", 34f)
        addTab.setOnClickListener { addTab() }
        tabBar.addView(addTab, LinearLayout.LayoutParams(dp(56), dp(42)))
        root.addView(tabBar, LinearLayout.LayoutParams(-1, dp(52)))

        contentFrame = FrameLayout(this).apply { setBackgroundColor(blue) }
        browserView = GeckoView(this)
        contentFrame.addView(browserView, FrameLayout.LayoutParams(-1, -1))
        homePanel = buildHomePanel()
        contentFrame.addView(homePanel, FrameLayout.LayoutParams(-1, -1))
        root.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        // Bottom toolbar inspired by the supplied reference: address/search, scan, home, tabs, menu.
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(7), dp(12), dp(8))
            setBackgroundColor(blue)
        }
        val addressGroup = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, dp(7), 0)
            background = rounded(0xFF2873B9.toInt(), 28)
        }
        val searchIcon = label("⌕", 29f)
        addressGroup.addView(searchIcon, LinearLayout.LayoutParams(dp(34), dp(46)))
        address = EditText(this).apply {
            hint = "搜索或输入网址"
            textSize = 12f
            setSingleLine(true)
            setTextColor(white)
            setHintTextColor(0xFFD9E9F8.toInt())
            setPadding(dp(5), 0, dp(3), 0)
            background = null
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO
        }
        addressGroup.addView(address, LinearLayout.LayoutParams(0, dp(46), 1f))
        val scan = label("▣", 22f)
        scan.setOnClickListener { launchScanner() }
        addressGroup.addView(scan, LinearLayout.LayoutParams(dp(38), dp(46)))
        bottom.addView(addressGroup, LinearLayout.LayoutParams(0, dp(50), 0.60f))
        val home = label("⌂", 32f)
        home.setOnClickListener { showHome() }
        bottom.addView(home, LinearLayout.LayoutParams(0, dp(50), 0.14f))
        tabCount = label("1", 17f)
        tabCount.background = rounded(0x332FFFFFFF.toInt(), 7)
        tabCount.setOnClickListener { showTabPicker() }
        bottom.addView(tabCount, LinearLayout.LayoutParams(0, dp(34), 0.12f))
        val menu = label("☰", 27f)
        menu.setOnClickListener { showBrowserMenu(menu) }
        bottom.addView(menu, LinearLayout.LayoutParams(0, dp(50), 0.14f))
        root.addView(bottom, LinearLayout.LayoutParams(-1, dp(66)))

        setContentView(root)
        address.setOnEditorActionListener { _, _, _ -> submitAddress(); true }
        searchIcon.setOnClickListener { submitAddress() }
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
        tabTitle.text = "◎   " + tabs[activeTab].label
        tabCount.text = tabs.size.toString()
    }

    private fun showTabPicker() {
        val items = tabs.mapIndexed { index, tab -> "${if (index == activeTab) "● " else ""}${tab.label}" }.toTypedArray()
        AlertDialog.Builder(this).setTitle("标签页").setItems(items) { _, which ->
            activeTab = which
            restoreActiveTab()
        }.setPositiveButton("新建标签页") { _, _ -> addTab() }.show()
    }

    private fun showBrowserMenu(anchor: View) {
        val options = arrayOf("后退", "前进", "刷新", "扫码", "新建标签页", "销毁浏览器", "重置浏览器")
        AlertDialog.Builder(this).setItems(options) { _, which ->
            when (which) {
                0 -> goBack()
                1 -> goForward()
                2 -> reload()
                3 -> launchScanner()
                4 -> addTab()
                5 -> confirmDestroy()
                6 -> confirmReset()
            }
        }.show()
    }

    private fun goBack() { try { session.goBack() } catch (_: Exception) { toast("没有可返回的页面") } }
    private fun goForward() { try { session.goForward() } catch (_: Exception) { toast("没有可前进的页面") } }
    private fun reload() { try { session.reload() } catch (_: Exception) { } }

    private fun launchScanner() {
        try {
            IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt("扫描二维码").setBeepEnabled(false).setOrientationLocked(true).initiateScan()
        } catch (_: Exception) { toast("扫码启动失败") }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            val contents = result.contents?.trim().orEmpty()
            if (contents.isNotBlank()) {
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
