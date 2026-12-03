package com.myuiu.app.ui.portal

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.myuiu.app.app
import com.myuiu.app.data.Credentials
import com.myuiu.app.data.Portal
import com.myuiu.app.ui.BackTopBar
import org.json.JSONObject

/** Hosts that stay inside the app; everything else opens in the phone's browser. */
private fun isInAppHost(host: String?): Boolean {
    if (host == null) return false
    return host == "uiu.ac.bd" ||
        host.endsWith(".uiu.ac.bd") ||
        // Microsoft 365 sign-in, used for UIU accounts.
        host == "login.microsoftonline.com" ||
        host == "login.live.com"
}

@OptIn(ExperimentalLayoutApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalScreen(portal: Portal, onBack: () -> Unit) {
    val context = LocalContext.current
    val credentials = context.app.credentials
    val appSettings = context.app.settings

    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingSave by remember { mutableStateOf<Credentials?>(null) }
    var filePathCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    // Auto sign-in is tried once per visit so a wrong saved password can't loop.
    val autoSubmitDone = remember { booleanArrayOf(false) }

    val fileChooser = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        filePathCallback?.onReceiveValue(
            WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data),
        )
        filePathCallback = null
    }

    val bridgeSupported = remember {
        portal.supportsLogin && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)
    }

    fun onBridgeMessage(data: String) {
        val json = runCatching { JSONObject(data) }.getOrNull() ?: return
        when (json.optString("type")) {
            "autosubmit" -> autoSubmitDone[0] = true
            "login" -> {
                val captured = Credentials(json.optString("u"), json.optString("p"))
                if (captured.password.isEmpty() || !appSettings.offerToSavePasswords) return
                if (captured == credentials.load(portal)) return
                pendingSave = captured
            }
        }
    }

    BackHandler(enabled = canGoBack) { webView?.goBack() }

    DisposableEffect(Unit) {
        onDispose {
            CookieManager.getInstance().flush()
            filePathCallback?.onReceiveValue(null)
        }
    }

    Scaffold(
        topBar = {
            BackTopBar(
                title = portal.title,
                onBack = onBack,
                actions = {
                    IconButton(onClick = { error = null; webView?.reload() }) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload")
                    }
                    IconButton(onClick = {
                        openExternally(context, Uri.parse(webView?.url ?: portal.url))
                    }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in browser")
                    }
                },
            )
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding(),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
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

                        if (bridgeSupported) {
                            WebViewCompat.addWebMessageListener(
                                this,
                                LoginScript.BRIDGE_NAME,
                                setOf(portal.origin),
                            ) { _, message, _, isMainFrame, _ ->
                                if (isMainFrame) message.data?.let(::onBridgeMessage)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView,
                                request: WebResourceRequest,
                            ): Boolean {
                                if (!request.isForMainFrame) return false
                                val uri = request.url
                                val web = uri.scheme == "http" || uri.scheme == "https"
                                if (web && isInAppHost(uri.host)) return false
                                openExternally(ctx, uri)
                                return true
                            }

                            override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) {
                                error = null
                            }

                            override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                                canGoBack = view.canGoBack()
                            }

                            override fun onPageFinished(view: WebView, url: String?) {
                                canGoBack = view.canGoBack()
                                if (!portal.supportsLogin) return
                                // Only ever inject (and fill passwords) on the portal's own host.
                                if (url == null || Uri.parse(url).host != portal.host) return
                                val saved = credentials.load(portal)
                                if (saved == null && !bridgeSupported) return
                                val autoSubmit = saved != null && bridgeSupported &&
                                    appSettings.autoSignIn && !autoSubmitDone[0]
                                view.evaluateJavascript(LoginScript.build(saved, autoSubmit), null)
                            }

                            override fun onReceivedError(
                                view: WebView,
                                request: WebResourceRequest,
                                err: WebResourceError,
                            ) {
                                if (request.isForMainFrame) {
                                    error = err.description?.toString() ?: "Could not load the page"
                                }
                            }
                        }

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView, newProgress: Int) {
                                progress = newProgress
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

                        loadUrl(portal.url)
                        webView = this
                    }
                },
                onRelease = { it.destroy() },
            )

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                )
            }

            error?.let { message ->
                ErrorPanel(
                    message = message,
                    onRetry = { error = null; webView?.reload() },
                )
            }
        }
    }

    pendingSave?.let { captured ->
        AlertDialog(
            onDismissRequest = { pendingSave = null },
            title = { Text("Save login for ${portal.title}?") },
            text = {
                Text(
                    "Username: ${captured.username.ifEmpty { "(empty)" }}\n\n" +
                        "The password is encrypted and kept only on this phone. " +
                        "It will be filled in next time you open ${portal.title}.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    credentials.save(portal, captured)
                    pendingSave = null
                    Toast.makeText(context, "Login saved", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { pendingSave = null }) { Text("Not now") }
            },
        )
    }
}

@Composable
private fun ErrorPanel(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.CloudOff, contentDescription = null)
        Text("Couldn't open this page", style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onRetry) { Text("Try again") }
    }
}

private fun openExternally(context: Context, uri: Uri) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "No app can open this link", Toast.LENGTH_SHORT).show()
    }
}

/** Saves lecture slides, PDFs and other files from the portals to Downloads. */
private fun startDownload(
    context: Context,
    url: String,
    userAgent: String?,
    contentDisposition: String?,
    mimeType: String?,
) {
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
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
            } else {
                setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName)
            }
        }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
        Toast.makeText(context, "Downloading $fileName", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
        Toast.makeText(context, "Download failed: ${e.message}", Toast.LENGTH_LONG).show()
    }
}
