package com.myuiu.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.myuiu.domain.portal.PortalSession

/** System back button/gesture (Android). Desktop has none, so it does nothing there. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit)

/**
 * The embedded browser for a portal: Android WebView or desktop Chromium.
 * When [hidden] is true the page keeps loading behind the "Signing in…" screen.
 */
@Composable
expect fun PortalBrowser(session: PortalSession, hidden: Boolean, modifier: Modifier)

/** Whether the platform can deliver messages from portal pages to the app. */
expect fun portalBridgeAvailable(): Boolean

/** Whether the embedded browser can be used yet (desktop downloads it on first use). */
sealed interface BrowserEngineStatus {
    data object Ready : BrowserEngineStatus
    /** [progress] is 0..1, or null when unknown. */
    data class Preparing(val message: String, val progress: Float?) : BrowserEngineStatus
    data class Failed(val message: String) : BrowserEngineStatus
}

@Composable
expect fun rememberBrowserEngineStatus(): BrowserEngineStatus
