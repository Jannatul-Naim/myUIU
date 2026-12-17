package com.myuiu.ui

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.myuiu.domain.portal.BrowserHandle
import com.myuiu.domain.portal.LoginScript
import com.myuiu.domain.portal.PortalHosts
import com.myuiu.domain.portal.PortalSession

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    BackHandler(enabled = enabled, onBack = onBack)
}

/** Android's WebView is part of the system, so it is always ready. */
@Composable
actual fun rememberBrowserEngineStatus(): BrowserEngineStatus = BrowserEngineStatus.Ready

actual fun portalBridgeAvailable(): Boolean =
    WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
actual fun PortalBrowser(session: PortalSession, hidden: Boolean, modifier: Modifier) {
    val portal = session.portal
    val currentHidden by rememberUpdatedState(hidden)
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

    val fileChooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        filePathCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        filePathCallback = null
    }

    DisposableEffect(session) {
        onDispose {
            session.handle = null
            CookieManager.getInstance().flush()
            filePathCallback?.onReceiveValue(null)
        }
    }

    AndroidView(
        modifier = modifier.imePadding().then(if (hidden) Modifier.alpha(0f) else Modifier),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    loadWithOverviewMode = true
                    useWideViewPort = true
                    builtInZoomControls = true
                    displayZoomControls = false
                    setSupportMultipleWindows(false)
                    javaScriptCanOpenWindowsAutomatically = false
                    allowFileAccess = false
                    allowContentAccess = false
                }
                val view = this
                CookieManager.getInstance().apply {
                    setAcceptCookie(true)
                    setAcceptThirdPartyCookies(view, true)
                }
                // While the "Signing in…" screen covers the page, it must not take taps.
                setOnTouchListener { _: View, _: MotionEvent -> currentHidden }

                if (session.bridgeAvailable) {
                    // Only the portal's own origin, and only its main frame, can talk to the app.
                    WebViewCompat.addWebMessageListener(this, LoginScript.BRIDGE_NAME, setOf(portal.origin)) { _, message, _, isMainFrame, _ ->
                        if (isMainFrame) message.data?.let(session::onBridgeMessage)
                    }
                }
                if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                    WebViewCompat.addDocumentStartJavaScript(this, session.scriptAtDocumentStart(), setOf(portal.origin))
                }

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        if (!request.isForMainFrame) return false
                        val url = request.url.toString()
                        val web = request.url.scheme == "http" || request.url.scheme == "https"
                        if (web && PortalHosts.isInApp(url)) return false
                        openExternally(ctx, request.url)
                        return true
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                        session.onPageStarted()
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        session.canGoBack = view.canGoBack()
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        session.canGoBack = view.canGoBack()
                        session.scriptAfterLoad(url)?.let { view.evaluateJavascript(it, null) }
                    }

                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) {
                            session.onMainFrameError(error.description?.toString() ?: "Could not load the page")
                        }
                    }
                }

                webChromeClient = object : WebChromeClient() {
                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                        session.progress = newProgress
                    }

                    override fun onShowFileChooser(
                        view: WebView,
                        callback: ValueCallback<Array<Uri>>,
                        params: FileChooserParams,
                    ): Boolean {
                        filePathCallback?.onReceiveValue(null)
                        filePathCallback = callback
                        return try {
                            fileChooser.launch(params.createIntent())
                            true
                        } catch (e: ActivityNotFoundException) {
                            filePathCallback = null
                            Toast.makeText(ctx, "No file picker available", Toast.LENGTH_SHORT).show()
                            false
                        }
                    }
                }

                setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                    startDownload(ctx, url, userAgent, contentDisposition, mimeType)
                }

                session.handle = object : BrowserHandle {
                    override fun loadUrl(url: String) = view.loadUrl(url)
                    override fun reload() = view.reload()
                    override fun goBack() = view.goBack()
                    override fun currentUrl(): String? = view.url
                    override fun runScript(script: String) = view.evaluateJavascript(script, null)
                }
                loadUrl(session.request.url)
            }
        },
        onRelease = { it.destroy() },
    )
}

private fun openExternally(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
    }
}

/** Files opened inside a portal (e.g. UCAM receipts) go to Downloads/myUIU. */
private fun startDownload(context: Context, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
    if (!URLUtil.isNetworkUrl(url)) {
        Toast.makeText(context, "This file can't be downloaded here. Try Open in browser.", Toast.LENGTH_LONG).show()
        return
    }
    val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
    try {
        val request = DownloadManager.Request(Uri.parse(url)).apply {
            setMimeType(mimeType)
            CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
            userAgent?.let { addRequestHeader("User-Agent", it) }
            setTitle(fileName)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "myUIU/$fileName")
            } else {
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "myUIU/$fileName")
            }
        }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
