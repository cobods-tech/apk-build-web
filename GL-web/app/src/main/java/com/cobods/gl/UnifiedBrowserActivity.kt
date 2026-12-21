package com.cobods.gl

import android.app.Activity
import android.app.AlertDialog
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
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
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
    private val blue = Color.rgb(43, 121, 199)
    private val iconColor = Color.WHITE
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
            strokeWidth = dp(1.8).toFloat()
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
            setBackgroundColor(blue)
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
        root.addView(tabBar, LinearLayout.LayoutParams(-1, dp(52)))

        contentFrame = FrameLayout(this).apply { setBackgroundColor(blue) }
        browserView = GeckoView(this)
        contentFrame.addView(browserView, FrameLayout.LayoutParams(-1, -1))
        homePanel = buildHomePanel()
        contentFrame.addView(homePanel, FrameLayout.LayoutParams(-1, -1))
        root.addView(contentFrame, LinearLayout.LayoutParams(-1, 0, 1f))

        // Compact minimalist toolbar: narrow address field, home, tab count and menu.
        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(10), dp(4), dp(10), dp(4)); setBackgroundColor(Color.WHITE) }
        val addressGroup = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(dp(7), 0, dp(5), 0); background = rounded(0xFFF1F2F4.toInt(), 22) }
        val shield = ToolbarIcon("search")
        addressGroup.addView(shield, LinearLayout.LayoutParams(dp(22), dp(34)))
        address = EditText(this).apply { hint = "搜索或输入网址"; textSize = 11f; setSingleLine(true); setTextColor(Color.DKGRAY); setHintTextColor(0xFF9298A1.toInt()); setPadding(dp(4), 0, dp(2), 0); background = null; imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_GO; ellipsize = android.text.TextUtils.TruncateAt.MIDDLE }
        addressGroup.addView(address, LinearLayout.LayoutParams(0, dp(36), 1f))
        val refresh = ToolbarIcon("tabs").apply { setOnClickListener { reload() } }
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
        tabTitle.text = tabs[activeTab].label
        (tabCount as? TextView)?.text = tabs.size.toString()
        address.hint = if (tabs[activeTab].url.isBlank()) "搜索或输入网址" else android.net.Uri.parse(tabs[activeTab].url).host ?: "网址"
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
