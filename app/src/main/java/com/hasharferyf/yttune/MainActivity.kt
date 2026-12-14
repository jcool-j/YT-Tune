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
    private lateinit var webView: PlayerView
    private lateinit var saver: MediaSaver
    private lateinit var banner: TextView
    private val origins = setOf("https://youtube.com", "https://www.youtube.com",
        "https://m.youtube.com", "https://music.youtube.com")
    private var playing = false
    private var serviceStarted = false
    private var hasVideo = false
    private var aspect = android.util.Rational(16, 9)
    private val controls: (String) -> Unit = { command -> control(command) }
    private val service by lazy { android.content.Intent(this, PlaybackService::class.java) }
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
        saver = MediaSaver(this)
        banner = Credits.banner(this)
        root.addView(banner)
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
        toolbar.addView(toolbarButton(R.drawable.ic_download, R.string.download_media) {
            if (ready()) webView.evaluateJavascript(
                "window.dispatchEvent(new CustomEvent('ytu:command',{detail:'download'}))", null)
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        toolbar.addView(toolbarButton(R.drawable.ic_pip, R.string.floating) {
            if (!enterFloating()) Toast.makeText(this, R.string.pip_hint, Toast.LENGTH_LONG).show()
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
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
        webView = PlayerView(this)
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
            mediaPlaybackRequiresUserGesture = true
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
                stopMedia()
                saver.cancel()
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
                    saver.cancel()
                    stopMedia()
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
            if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
                WebViewCompat.addWebMessageListener(webView, "TunePort", origins) { view, msg, origin, main, reply ->
                    if (!main || view !== webView || !ready() || msg.type != androidx.webkit.WebMessageCompat.TYPE_STRING ||
                        !trusted(origin) || origin.host != Uri.parse(view.url ?: "").host) return@addWebMessageListener
                    val text = msg.data ?: return@addWebMessageListener
                    if (text.length > 65700) return@addWebMessageListener
                    if (text.startsWith("media|")) media(text)
                    else saver.handle(text, reply, lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
                        && !isInPictureInPictureMode)
                }
                val adapter = assets.open("native.js").bufferedReader().use { it.readText() }
                // Both upstream save sites are async functions. Wait for the native file commit
                // before upstream marks a download complete. Keep the vendored source intact.
                val adapted = youtubeScript
                    .replace("saveFile(parts, name, mime);",
                        "await window.tuneSave(new Blob(parts,{type:mime}),name,abort.signal);")
                    .replace("saveFile(parts, safeName(busy.meta.title || id) + ext, mime);",
                        "await window.tuneSave(new Blob(parts,{type:mime}),safeName(busy.meta.title || id)+ext,busy.abort?.signal);")
                WebViewCompat.addDocumentStartJavaScript(webView, adapter + "\n" + adapted, origins)
            } else {
                WebViewCompat.addDocumentStartJavaScript(webView, youtubeScript, origins)
                Toast.makeText(this, R.string.unsupported, Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(this, R.string.unsupported, Toast.LENGTH_LONG).show()
        }
    }

    private fun ready() = !rendererLost && !isFinishing && !isDestroyed && !pageFailed

    private fun trusted(uri: Uri) = uri.scheme == "https" && uri.port in listOf(-1,443) &&
        uri.userInfo == null && "https://" + uri.host in origins

    private fun control(command: String) {
        if (ready() && trusted(Uri.parse(webView.url ?: "")))
            webView.evaluateJavascript("window.tuneControl?.('$command')", null)
    }

    private fun media(text: String) {
        if (text.length > 48) return
        val f = text.split('|')
        if (f.size != 4 || f[1] !in listOf("play","pause","end")) return
        val width = f[2].toIntOrNull() ?: return
        val height = f[3].toIntOrNull() ?: return
        if (width !in 0..16384 || height !in 0..16384) return
        hasVideo = width > 0 && height > 0
        if (hasVideo) aspect = android.util.Rational((width * 1000 / height).coerceIn(500,2000),1000)
        if (f[1] == "end") { stopMedia(); return }
        playing = f[1] == "play"
        if (!playing && !serviceStarted) return
        if (!serviceStarted && !lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) return
        PlaybackService.control = controls
        runCatching {
            val intent = android.content.Intent(service).setAction(if (playing) "playing" else "paused")
            if (!serviceStarted) startForegroundService(intent) else startService(intent)
            serviceStarted = true
        }.onFailure {
            serviceStarted = false
            Toast.makeText(this, R.string.background_error, Toast.LENGTH_LONG).show()
        }
        webView.keepPlaying = playing && serviceStarted
    }

    private fun stopMedia() {
        if (!rendererLost) webView.keepPlaying = false
        playing = false
        hasVideo = false
        if (PlaybackService.control === controls) {
            PlaybackService.control = null
            stopService(service)
        }
        serviceStarted = false
    }

    private fun enterFloating(): Boolean {
        if (!ready() || !playing || !hasVideo || isInPictureInPictureMode ||
            !packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)) return false
        return runCatching {
            enterPictureInPictureMode(android.app.PictureInPictureParams.Builder().setAspectRatio(aspect).build())
        }.getOrDefault(false)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (customView != null) enterFloating()
    }

    override fun onPictureInPictureModeChanged(active: Boolean, config: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(active, config)
        toolbar.visibility = if (active || customView != null) View.GONE else View.VISIBLE
        banner.textSize = if (active) 12f else 16f
        control(if (active && customView == null) "float" else "restore")
    }

    override fun onResume() {
        super.onResume()
        if (this::webView.isInitialized) control("status")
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
        toolbar.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        if (isInPictureInPictureMode) control("float")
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
        saver.cancel()
        stopMedia()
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
        saver.close()
        stopMedia()
        splash?.removeCallbacks(dismissCredit)
        hideCustomView()
        if (this::webView.isInitialized && !rendererLost) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }
}
