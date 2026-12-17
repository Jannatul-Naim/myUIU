package com.myuiu.domain.portal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** Commands a platform browser exposes to the shared portal screen. */
interface BrowserHandle {
    fun loadUrl(url: String)
    fun reload()
    fun goBack()
    fun currentUrl(): String?
    fun runScript(script: String)
}

/**
 * State and decisions for one open portal, shared by the Android WebView and the
 * desktop Chromium implementations. Platform code reports events here and asks
 * which scripts to inject; it never decides anything about logins itself.
 */
class PortalSession(
    val request: PortalRequest,
    private val savedLogin: () -> Credentials?,
    autoSignIn: Boolean,
    private val offerToSave: () -> Boolean,
    /** Whether the platform can deliver bridge messages (needed for sign-in tracking). */
    val bridgeAvailable: Boolean,
    /** Opens a link that doesn't belong in the app in the system browser. */
    val openExternally: (String) -> Unit = {},
    /** Shows a short message (e.g. "Saved to Downloads/…"). */
    val notify: (String) -> Unit = {},
) {
    val portal: Portal get() = request.portal

    val signIn = SignInController(
        autoSignIn = autoSignIn && bridgeAvailable && portal.supportsLogin,
        hasCredentials = savedLogin() != null,
    )

    var progress by mutableIntStateOf(0)
    var canGoBack by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    /** A login the user just typed, waiting for "Save?" confirmation. */
    var pendingSave by mutableStateOf<Credentials?>(null)

    /** Set when a debug capture arrives; the screen saves it and clears this. */
    var pendingCapture by mutableStateOf<String?>(null)
    var captureError by mutableStateOf<String?>(null)

    var handle: BrowserHandle? = null

    /** Script to run after a page finishes loading, or null for pages that must not get it. */
    fun scriptAfterLoad(url: String?): String? {
        if (!portal.supportsLogin || !PortalHosts.isPortalPage(portal, url)) return null
        // After a rejected saved password, prefill only the ID so the user types a fresh one.
        val saved = savedLogin()?.let { if (signIn.phase == SignInController.Phase.Failed) it.copy(password = "") else it }
        if (saved == null && !bridgeAvailable) return null
        return LoginScript.build(
            saved,
            autoSubmit = signIn.mayAutoSubmit,
            settleChecks = if (portal.isSinglePageApp) SPA_SETTLE_CHECKS else 3,
        )
    }

    private var deepLinkRestored = false

    /**
     * After an automatic sign-in some portals land on their home page instead of the
     * page that was asked for (e.g. Section Selection). Open it once, never more.
     */
    private fun returnToRequestedPage() {
        if (deepLinkRestored || PortalHosts.samePage(request.url, portal.homeUrl)) return
        val h = handle ?: return
        val current = h.currentUrl()
        if (!PortalHosts.isPortalPage(portal, current) || PortalHosts.samePage(current, request.url)) return
        deepLinkRestored = true
        h.loadUrl(request.url)
    }

    /** Script to run as early as possible on every portal page (debug network log). */
    fun scriptAtDocumentStart(): String = DebugCaptureScripts.networkRecorder

    /** Called for messages from the portal's own main frame only. */
    fun onBridgeMessage(data: String) {
        val json = runCatching { Json.parseToJsonElement(data).jsonObject }.getOrNull() ?: return
        when (json.string("type")) {
            "state" -> when {
                json.bool("stuck") == true -> signIn.onStuck()
                json.bool("hasLogin") == true -> signIn.onLoginPage()
                json.bool("hasLogin") == false -> {
                    signIn.onNotLoginPage()
                    if (signIn.submitted) returnToRequestedPage()
                }
            }
            "autosubmit" -> signIn.onAutoSubmitted()
            "login" -> {
                val captured = Credentials(json.string("u").orEmpty(), json.string("p").orEmpty())
                if (captured.password.isEmpty() || !offerToSave()) return
                if (captured == savedLogin()) return
                pendingSave = captured
            }
            "capture" -> {
                val html = json.string("html")
                if (html != null) pendingCapture = html else captureError = json.string("error") ?: "Capture failed"
            }
        }
    }

    fun onPageStarted() {
        error = null
    }

    fun onMainFrameError(message: String) {
        error = message
        signIn.onLoadError()
    }

    fun requestCapture() {
        val h = handle
        if (h == null || !bridgeAvailable || !PortalHosts.isPortalPage(portal, h.currentUrl())) {
            captureError = "Debug capture only works on ${portal.title} pages."
            return
        }
        h.runScript(DebugCaptureScripts.capture)
    }

    private companion object {
        const val SPA_SETTLE_CHECKS = 8
    }

    private fun JsonObject.string(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.bool(key: String): Boolean? = (this[key] as? JsonPrimitive)?.booleanOrNull
}
