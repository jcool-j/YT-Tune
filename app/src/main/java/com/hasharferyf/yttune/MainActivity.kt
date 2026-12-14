package com.hasharferyf.yttune

import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.ImageButton
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var backButton: ImageButton
    private lateinit var toolbar: LinearLayout
    private lateinit var webContainer: FrameLayout
    private var splash: View? = null
    private lateinit var failurePanel: LinearLayout
    private lateinit var failureMessage: TextView
    private lateinit var reloadButton: ImageButton
    private var rendererLost = false
    private var pageFailed = false
    private var pageLoading = false
    private var previousSystemUiVisibility = 0
    private val dismissCredit = Runnable {
        splash?.let { (it.parent as? ViewGroup)?.removeView(it) }
        splash = null
    }
    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val startUrl = "https://m.youtube.com/"
    private val youtubeScript by lazy {
        assets.open("youtube-premium.js").bufferedReader().use { it.readText() }
    }
    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF111111.toInt())
        }

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                androidx.core.view.WindowInsetsCompat.Type.displayCutout())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        root.addView(Credits.banner(this))
        toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), 0, dp(8), 0)
            setBackgroundColor(0xFF202020.toInt())
        }
        backButton = toolbarButton(R.drawable.ic_back, R.string.back) {
            if (!rendererLost && webView.canGoBack()) webView.goBack()
        }.apply { isEnabled = false }
        val title = TextView(this).apply {
            setText(R.string.app_name)
            textSize = 18f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textDirection = View.TEXT_DIRECTION_LTR
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dp(8), 0, dp(4), 0)
        }
        reloadButton = toolbarButton(R.drawable.ic_reload, R.string.reload) {
            if (!rendererLost) webView.reload()
        }
        val about = toolbarButton(R.drawable.ic_about, R.string.about) { showAbout() }
        toolbar.addView(backButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        toolbar.addView(title, LinearLayout.LayoutParams(0, dp(48), 1f))
        toolbar.addView(reloadButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        toolbar.addView(about, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(toolbar)

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
        }
        root.addView(progress, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(2)
        ))

        webContainer = FrameLayout(this)
        webView = WebView(this)
        webContainer.addView(webView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        failurePanel = makeFailurePanel()
        webContainer.addView(failurePanel, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(webContainer, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        val frame = FrameLayout(this)
        frame.addView(root)
        if (savedInstanceState == null) {
            splash = Credits.panel(this, true).also {
                frame.addView(it)
                it.postDelayed(dismissCredit, 4000L)
            }
        }
        setContentView(frame)
        configureWebView()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (customView != null) hideCustomView()
                else if (!rendererLost && webView.canGoBack()) webView.goBack()
                else finish()
            }
        })
        if (savedInstanceState == null || webView.restoreState(savedInstanceState) == null) {
            webView.loadUrl(startUrl)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, false)
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                if (UrlPolicy.page(request.url.toString())) return false
                if (request.isForMainFrame) Toast.makeText(this@MainActivity, R.string.blocked, Toast.LENGTH_SHORT).show()
                return true
            }
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                if (rendererLost || view !== webView) return
                if (!UrlPolicy.page(url)) {
                    view.stopLoading()
                    showFailure(R.string.blocked)
                    return
                }
                pageFailed = false
                pageLoading = true
                failurePanel.visibility = View.GONE
                progress.progress = 0
                updateProgressVisibility()
                backButton.isEnabled = view.canGoBack()
            }
            override fun onPageFinished(view: WebView, url: String) {
                if (rendererLost || view !== webView) return
                pageLoading = false
                updateProgressVisibility()
                backButton.isEnabled = view.canGoBack()
            }
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && !rendererLost && view === webView) {
                    showFailure(R.string.network_failure)
                }
            }
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                if (view === webView && !rendererLost) {
                    rendererLost = true
                    customViewCallback = null
                    hideCustomView()
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                    backButton.isEnabled = false
                    reloadButton.isEnabled = false
                    showFailure(R.string.renderer_failure)
                }
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                if (rendererLost || view !== webView) return
                progress.progress = newProgress
                updateProgressVisibility()
            }
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null || pageFailed || rendererLost) {
                    callback.onCustomViewHidden()
                    return
                }
                customView = view
                customViewCallback = callback
                previousSystemUiVisibility = window.decorView.systemUiVisibility
                toolbar.visibility = View.GONE
                updateProgressVisibility()
                webContainer.addView(view, FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                ))
                window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                )
            }
            override fun onHideCustomView() = hideCustomView()
        }

        webView.setDownloadListener { url, _, disposition, mime, _ ->
            if (!rendererLost && !isFinishing && !isDestroyed) handleDownload(url, disposition, mime)
        }

        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(
                webView, youtubeScript,
                setOf("https://youtube.com", "https://www.youtube.com", "https://m.youtube.com", "https://music.youtube.com")
            )
        } else {
            Toast.makeText(this, R.string.unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun handleDownload(url: String?, disposition: String?, mime: String?) {
        if (url == null || !UrlPolicy.media(url) || android.os.Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, R.string.unavailable, Toast.LENGTH_LONG).show()
            return
        }
        val name = UrlPolicy.filename(URLUtil.guessFileName(url, disposition, mime))
        AlertDialog.Builder(this)
            .setCustomTitle(Credits.banner(this))
            .setMessage(getString(R.string.confirm_download, name))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val result = runCatching {
                    val request = DownloadManager.Request(Uri.parse(url))
                        .setTitle(name)
                        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    getSystemService(DownloadManager::class.java)!!.enqueue(request)
                }
                Toast.makeText(this, if (result.isSuccess) R.string.started else R.string.unavailable, Toast.LENGTH_LONG).show()
            }.show()
    }

    private fun hideCustomView() {
        val view = customView ?: return
        val callback = customViewCallback
        customView = null
        customViewCallback = null
        webContainer.removeView(view)
        toolbar.visibility = View.VISIBLE
        window.decorView.systemUiVisibility = previousSystemUiVisibility
        updateProgressVisibility()
        callback?.onCustomViewHidden()
    }

    private fun updateProgressVisibility() {
        progress.visibility = if (pageLoading && !pageFailed && customView == null && progress.progress < 100) {
            View.VISIBLE
        } else View.GONE
    }

    private fun toolbarButton(icon: Int, label: Int, click: () -> Unit) = ImageButton(this).apply {
        setImageResource(icon)
        contentDescription = getString(label)
        val background = android.util.TypedValue()
        if (theme.resolveAttribute(android.R.attr.selectableItemBackground, background, true)) {
            setBackgroundResource(background.resourceId)
        }
        setOnClickListener { click() }
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setCustomTitle(Credits.banner(this))
            .setView(Credits.panel(this, false))
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }

    private fun makeFailurePanel(): LinearLayout {
        failureMessage = TextView(this).apply {
            setTextAppearance(android.R.style.TextAppearance_Material_Title)
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        val retry = Button(this).apply {
            setText(R.string.retry)
            setOnClickListener {
                if (rendererLost) recreate()
                else {
                    pageFailed = false
                    pageLoading = true
                    failurePanel.visibility = View.GONE
                    progress.progress = 0
                    updateProgressVisibility()
                    webView.reload()
                }
            }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(12), dp(20), dp(12))
            setBackgroundColor(0xFF202020.toInt())
            isClickable = true
            visibility = View.GONE
            addView(failureMessage, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            addView(retry, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) })
        }
    }

    private fun showFailure(message: Int) {
        pageFailed = true
        pageLoading = false
        hideCustomView()
        updateProgressVisibility()
        failureMessage.setText(message)
        failurePanel.visibility = View.VISIBLE
        failurePanel.bringToFront()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    override fun onSaveInstanceState(outState: Bundle) {
        if (!rendererLost) webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        splash?.removeCallbacks(dismissCredit)
        hideCustomView()
        if (this::webView.isInitialized && !rendererLost) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }
}
