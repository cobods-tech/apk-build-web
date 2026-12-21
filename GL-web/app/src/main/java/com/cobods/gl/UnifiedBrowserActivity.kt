package com.cobods.gl

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.google.zxing.integration.android.IntentIntegrator
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** User-facing browser powered by the process-wide GeckoView engine. */
class UnifiedBrowserActivity : Activity() {
    private lateinit var browserView: GeckoView
    private lateinit var session: GeckoSession
    private lateinit var address: EditText
    private lateinit var status: TextView
    private val homeUrl = "https://www.google.com/"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        buildUi()
        attachBrowser()
        navigate(intent.getStringExtra("url").orEmpty().ifBlank { homeUrl })
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun buildUi() {
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            )
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(18, 19, 22))
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
            setBackgroundColor(Color.rgb(28, 30, 34))
        }
        address = EditText(this).apply {
            hint = "输入网址或搜索"
            textSize = 13f
            singleLine = true
            setTextColor(Color.WHITE)
            setHintTextColor(0xFF9AA0A6.toInt())
            setPadding(dp(10), 0, dp(10), 0)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xFF34373D.toInt())
                cornerRadius = dp(12).toFloat()
            }
        }
        bar.addView(address, LinearLayout.LayoutParams(0, dp(42), 1f))
        bar.addView(makeButton("前往") { submitAddress() }, LinearLayout.LayoutParams(dp(54), dp(42)))
        root.addView(bar, LinearLayout.LayoutParams(-1, dp(54)))
        browserView = GeckoView(this)
        root.addView(browserView, LinearLayout.LayoutParams(-1, 0, 1f))
        status = TextView(this).apply {
            text = "GeckoView 浏览器"
            textSize = 10f
            setTextColor(0xFFB7C0CC.toInt())
            setPadding(dp(12), dp(3), dp(12), dp(3))
            setBackgroundColor(0xFF1C1E22.toInt())
        }
        root.addView(status, LinearLayout.LayoutParams(-1, dp(24)))
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(3), dp(4), dp(3))
            setBackgroundColor(0xFF1C1E22.toInt())
        }
        listOf(
            "‹" to { goBack() }, "›" to { goForward() }, "↻" to { reload() },
            "扫码" to { launchScanner() }, "主页" to { navigate(homeUrl) },
            "销毁" to { confirmDestroy() }, "重置" to { confirmReset() }
        ).forEach { (label, action) ->
            tools.addView(makeButton(label, action), LinearLayout.LayoutParams(0, dp(42), 1f))
        }
        root.addView(tools, LinearLayout.LayoutParams(-1, dp(48)))
        setContentView(root)
        address.setOnEditorActionListener { _, _, _ -> submitAddress(); true }
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 11f
            isAllCaps = false
            setTextColor(Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(0xFF343A42.toInt())
            setOnClickListener { action() }
        }

    private fun attachBrowser() {
        session = GeckoBrowserCore.acquireSession(this)
        browserView.setSession(session)
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String) {
                runOnUiThread { status.text = title.take(80).ifBlank { "网页已加载" } }
            }
        }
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
        address.setText(url)
        session.loadUri(url)
        status.text = "正在加载…"
    }

    private fun submitAddress() = navigate(address.text.toString())
    private fun goBack() { try { session.goBack() } catch (_: Exception) { toast("没有可返回的页面") } }
    private fun goForward() { try { session.goForward() } catch (_: Exception) { toast("没有可前进的页面") } }
    private fun reload() { try { session.reload(); status.text = "正在刷新…" } catch (_: Exception) { } }

    private fun launchScanner() {
        try {
            IntentIntegrator(this).setDesiredBarcodeFormats(IntentIntegrator.QR_CODE)
                .setPrompt("扫描二维码").setBeepEnabled(false).setOrientationLocked(false).initiateScan()
        } catch (_: Exception) { toast("扫码启动失败") }
    }

    @Deprecated("Deprecated in Android")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val result = IntentIntegrator.parseActivityResult(requestCode, resultCode, data)
        if (result != null) {
            val contents = result.contents?.trim().orEmpty()
            if (contents.isNotBlank()) {
                val looksLikeUrl = contents.startsWith("http://", true) ||
                    contents.startsWith("https://", true) ||
                    (!contents.contains(" ") && contents.contains("."))
                val url = if (looksLikeUrl) normalizeInput(contents) else null
                if (url != null) navigate(url) else {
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
                status.text = "正在清理浏览器数据…"
                GeckoBrowserCore.resetAllData(this) { success ->
                    if (isFinishing || isDestroyed) return@resetAllData
                    attachBrowser()
                    navigate(homeUrl)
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
        try { session.goBack() } catch (_: Exception) { super.onBackPressed() }
    }
}
