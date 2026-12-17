package com.myuiu.ui

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.unit.dp
import com.myuiu.data.elms.ElmsRepository
import com.myuiu.domain.portal.BrowserHandle
import com.myuiu.domain.portal.LoginScript
import com.myuiu.domain.portal.PortalHosts
import com.myuiu.domain.portal.PortalSession
import com.myuiu.platform.BrowserEngine
import com.myuiu.platform.DesktopPlatform
import dev.datlag.kcef.KCEF
import dev.datlag.kcef.KCEFBrowser
import dev.datlag.kcef.KCEFClient
import org.cef.browser.CefBrowser
import org.cef.browser.CefFrame
import org.cef.browser.CefMessageRouter
import org.cef.browser.CefRendering
import org.cef.callback.CefBeforeDownloadCallback
import org.cef.callback.CefDownloadItem
import org.cef.callback.CefDownloadItemCallback
import org.cef.callback.CefQueryCallback
import org.cef.CefSettings
import org.cef.handler.CefDisplayHandlerAdapter
import org.cef.handler.CefDownloadHandlerAdapter
import org.cef.handler.CefLifeSpanHandlerAdapter
import org.cef.handler.CefLoadHandler
import org.cef.handler.CefLoadHandlerAdapter
import org.cef.handler.CefMessageRouterHandlerAdapter
import org.cef.handler.CefRequestHandlerAdapter
import org.cef.network.CefRequest
import java.awt.BorderLayout
import java.io.File
import javax.swing.JPanel
import javax.swing.SwingUtilities

/** Desktop has no system back button; the toolbar's back arrow is used instead. */
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit

actual fun portalBridgeAvailable(): Boolean = true

@Composable
actual fun rememberBrowserEngineStatus(): BrowserEngineStatus {
    val status by BrowserEngine.status.collectAsState()
    return status
}

@Composable
actual fun PortalBrowser(session: PortalSession, hidden: Boolean, modifier: Modifier) {
    val view = remember(session) { ChromiumPortalView(session) }
    DisposableEffect(view) {
        onDispose { view.dispose() }
    }
    // Chromium is a native window that always draws above Compose content, so while the
    // "Signing in…" screen shows it shrinks to a single pixel and keeps loading.
    SwingPanel(
        factory = { view.panel },
        modifier = if (hidden) Modifier.size(1.dp) else modifier,
    )
}

/** One Chromium browser for one open portal, wired to its [PortalSession]. */
private class ChromiumPortalView(private val session: PortalSession) {
    private val portal = session.portal
    private val client: KCEFClient = KCEF.newClientBlocking()
    private val router: CefMessageRouter = CefMessageRouter.create(
        CefMessageRouter.CefMessageRouterConfig(QUERY_FUNCTION, CANCEL_FUNCTION),
    )
    private val browser: KCEFBrowser
    val panel = JPanel(BorderLayout())
    private val announcedDownloads = mutableSetOf<Int>()

    init {
        router.addHandler(object : CefMessageRouterHandlerAdapter() {
            override fun onQuery(
                browser: CefBrowser,
                frame: CefFrame,
                queryId: Long,
                request: String,
                persistent: Boolean,
                callback: CefQueryCallback,
            ): Boolean {
                // Same rule as Android: only the portal's own main frame may talk to the app.
                val trusted = frame.isMain && PortalHosts.isPortalPage(portal, frame.url)
                if (trusted) ui { session.onBridgeMessage(request) }
                callback.success("")
                return true
            }
        }, true)
        client.addMessageRouter(router)

        client.addLoadHandler(object : CefLoadHandlerAdapter() {
            override fun onLoadStart(browser: CefBrowser, frame: CefFrame, transitionType: CefRequest.TransitionType) {
                if (!frame.isMain) return
                ui { session.onPageStarted() }
                if (PortalHosts.isPortalPage(portal, frame.url)) {
                    frame.executeJavaScript(BRIDGE_SHIM + session.scriptAtDocumentStart(), frame.url, 0)
                }
            }

            override fun onLoadEnd(browser: CefBrowser, frame: CefFrame, httpStatusCode: Int) {
                if (!frame.isMain) return
                val url = frame.url
                ui {
                    session.canGoBack = browser.canGoBack()
                    // The CefFrame is only valid during this callback, so run on the main frame.
                    session.scriptAfterLoad(url)?.let { browser.executeJavaScript(BRIDGE_SHIM + it, url, 0) }
                }
            }

            override fun onLoadError(
                browser: CefBrowser,
                frame: CefFrame,
                errorCode: CefLoadHandler.ErrorCode,
                errorText: String?,
                failedUrl: String?,
            ) {
                if (!frame.isMain || errorCode == CefLoadHandler.ErrorCode.ERR_ABORTED) return
                ui { session.onMainFrameError(errorText?.takeIf { it.isNotBlank() } ?: errorCode.name) }
            }

            override fun onLoadingStateChange(browser: CefBrowser, isLoading: Boolean, canGoBack: Boolean, canGoForward: Boolean) {
                ui {
                    session.canGoBack = canGoBack
                    session.progress = if (isLoading) 30 else 100
                }
            }
        })

        if (DEBUG) {
            client.addDisplayHandler(object : CefDisplayHandlerAdapter() {
                override fun onConsoleMessage(
                    browser: CefBrowser,
                    level: CefSettings.LogSeverity,
                    message: String?,
                    source: String?,
                    line: Int,
                ): Boolean {
                    System.err.println("[portal console] $level $message ($source:$line)")
                    return false
                }
            })
        }

        client.addRequestHandler(object : CefRequestHandlerAdapter() {
            override fun onBeforeBrowse(
                browser: CefBrowser,
                frame: CefFrame,
                request: CefRequest,
                userGesture: Boolean,
                isRedirect: Boolean,
            ): Boolean {
                if (!frame.isMain) return false
                val url = request.url ?: return false
                if (stayInApp(url)) return false
                ui { session.openExternally(url) }
                return true
            }
        })

        client.addLifeSpanHandler(object : CefLifeSpanHandlerAdapter() {
            // Links that open a new window open in this browser (portal) or the system browser.
            override fun onBeforePopup(browser: CefBrowser, frame: CefFrame, targetUrl: String?, targetFrameName: String?): Boolean {
                val url = targetUrl ?: return true
                if (stayInApp(url)) browser.loadURL(url) else ui { session.openExternally(url) }
                return true
            }
        })

        client.addDownloadHandler(object : CefDownloadHandlerAdapter() {
            override fun onBeforeDownload(
                browser: CefBrowser,
                downloadItem: CefDownloadItem,
                suggestedName: String?,
                callback: CefBeforeDownloadCallback,
            ) {
                val dir = File(DesktopPlatform.downloadsDir(), ElmsRepository.ROOT_FOLDER).apply { mkdirs() }
                val name = ElmsRepository.safeName(suggestedName?.takeIf { it.isNotBlank() } ?: "download")
                callback.Continue(uniqueFile(dir, name).absolutePath, false)
            }

            override fun onDownloadUpdated(browser: CefBrowser, downloadItem: CefDownloadItem, callback: CefDownloadItemCallback) {
                if (downloadItem.isComplete && announcedDownloads.add(downloadItem.id)) {
                    val path = downloadItem.fullPath
                    ui { session.notify("Saved to $path") }
                }
            }
        })

        browser = client.createBrowser(session.request.url, CefRendering.DEFAULT, false)
        panel.add(browser.uiComponent, BorderLayout.CENTER)

        session.handle = object : BrowserHandle {
            override fun loadUrl(url: String) = browser.loadURL(url)
            override fun reload() = browser.reload()
            override fun goBack() = browser.goBack()
            override fun currentUrl(): String? = browser.url
            override fun runScript(script: String) = browser.executeJavaScript(BRIDGE_SHIM + script, browser.url, 0)
        }
    }

    private fun stayInApp(url: String): Boolean =
        url.startsWith("about:") || url.startsWith("data:") || url.startsWith("blob:") ||
            ((url.startsWith("https://") || url.startsWith("http://")) && PortalHosts.isInApp(url))

    fun dispose() {
        session.handle = null
        runCatching { client.removeMessageRouter(router) }
        runCatching { router.dispose() }
        runCatching { browser.dispose() }
        runCatching { client.dispose() }
    }

    private fun uniqueFile(dir: File, name: String): File {
        var file = File(dir, name)
        var n = 1
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }
        while (file.exists()) file = File(dir, "$base (${n++})$ext")
        return file
    }

    private companion object {
        const val QUERY_FUNCTION = "myuiuQuery"
        const val CANCEL_FUNCTION = "myuiuQueryCancel"

        /** Gives portal pages the same `window.myuiuBridge.postMessage` API Android has. */
        val BRIDGE_SHIM = """
            if (!window.${LoginScript.BRIDGE_NAME} && window.$QUERY_FUNCTION) {
              window.${LoginScript.BRIDGE_NAME} = { postMessage: function (m) {
                window.$QUERY_FUNCTION({ request: String(m), persistent: false, onSuccess: function () {}, onFailure: function () {} });
              } };
            }
        """.trimIndent() + "\n"

        fun ui(block: () -> Unit) = SwingUtilities.invokeLater(block)

        /** Start with -Dmyuiu.debug=true to see portal console messages (never in releases). */
        val DEBUG = System.getProperty("myuiu.debug") == "true"
    }
}
