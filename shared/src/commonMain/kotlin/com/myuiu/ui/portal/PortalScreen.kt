package com.myuiu.ui.portal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myuiu.AppGraph
import com.myuiu.data.elms.ElmsRepository
import com.myuiu.domain.portal.PortalRequest
import com.myuiu.domain.portal.PortalSession
import com.myuiu.domain.portal.SignInController
import com.myuiu.platform.SaveRequest
import com.myuiu.ui.BackTopBar
import com.myuiu.ui.BrowserEngineStatus
import com.myuiu.ui.rememberBrowserEngineStatus
import com.myuiu.ui.PlatformBackHandler
import com.myuiu.ui.PortalBrowser
import com.myuiu.ui.home.icon
import com.myuiu.ui.portalBridgeAvailable
import com.myuiu.ui.settings.EditLoginDialog
import kotlinx.coroutines.delay

@Composable
fun PortalScreen(graph: AppGraph, request: PortalRequest, onClose: () -> Unit) {
    val portal = request.portal
    val bridge = portalBridgeAvailable()
    val session = remember(request) {
        PortalSession(
            request = request,
            savedLogin = { graph.credentials.loginFor(portal) },
            autoSignIn = graph.settings.autoSignIn,
            offerToSave = { graph.settings.offerToSavePasswords },
            bridgeAvailable = bridge,
            openExternally = graph.platform::openInBrowser,
            notify = graph.platform::showMessage,
        )
    }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmCapture by remember { mutableStateOf(false) }
    var editLogin by remember { mutableStateOf(false) }

    val engine = rememberBrowserEngineStatus()
    val engineReady = engine == BrowserEngineStatus.Ready
    // The sign-in timeout starts once the browser exists (desktop downloads it on first use).
    LaunchedEffect(session, engineReady) {
        if (!engineReady) return@LaunchedEffect
        delay(SignInController.TIMEOUT_MILLIS)
        session.signIn.onTimeout()
    }

    PlatformBackHandler(enabled = true) {
        if (session.canGoBack) session.handle?.goBack() else onClose()
    }

    // Save a debug capture when the page sends it.
    LaunchedEffect(session.pendingCapture) {
        val html = session.pendingCapture ?: return@LaunchedEffect
        session.pendingCapture = null
        try {
            val saved = graph.platform.files.saveText(
                SaveRequest(
                    folders = listOf(ElmsRepository.ROOT_FOLDER, "debug"),
                    fileName = "${portal.id}-${graph.platform.nowMillis()}.html",
                    mimeType = "text/html",
                ),
                html,
            )
            graph.platform.showMessage("Saved to ${saved.displayPath}")
        } catch (e: Exception) {
            graph.platform.showMessage("Couldn't save the capture: ${e.message}")
        }
    }
    LaunchedEffect(session.captureError) {
        session.captureError?.let { graph.platform.showMessage(it); session.captureError = null }
    }

    Scaffold(
        topBar = {
            BackTopBar(request.title, onClose) {
                IconButton(onClick = { session.error = null; session.handle?.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reload")
                }
                IconButton(onClick = { graph.platform.openInBrowser(session.handle?.currentUrl() ?: request.url) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open in browser")
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (portal.supportsLogin) {
                            DropdownMenuItem(
                                text = { Text("Edit saved login") },
                                onClick = { menuOpen = false; editLogin = true },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Save page for debugging") },
                            leadingIcon = { Icon(Icons.Filled.BugReport, contentDescription = null) },
                            onClick = { menuOpen = false; confirmCapture = true },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Desktop's browser is a native window that always draws on top, so banners and
        // progress sit above it in a column, and full-screen panels hide it instead.
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (session.signIn.phase == SignInController.Phase.Failed) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                ) {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            when (session.signIn.failure) {
                                SignInController.Failure.NOT_FINISHED ->
                                    "Signing in to ${portal.title} didn't finish. Check the page below and sign in. " +
                                        "If your password changed, update the saved login."
                                else ->
                                    "Your saved ${portal.title} password didn't work. Sign in below; the app will offer to save the new one."
                            },
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Row {
                            TextButton(onClick = { editLogin = true }) { Text("Edit saved login") }
                            TextButton(onClick = { session.signIn.dismissFailure() }) { Text("Dismiss") }
                        }
                    }
                }
            }
            if (session.progress in 1..99 && !session.signIn.overlayVisible) {
                LinearProgressIndicator(progress = { session.progress / 100f }, modifier = Modifier.fillMaxWidth())
            }
            Box(Modifier.fillMaxWidth().weight(1f)) {
                when (engine) {
                    is BrowserEngineStatus.Preparing -> {
                        EnginePreparingPanel(engine)
                        return@Box
                    }
                    is BrowserEngineStatus.Failed -> {
                        EngineFailedPanel(engine.message) { graph.platform.openInBrowser(request.url) }
                        return@Box
                    }
                    BrowserEngineStatus.Ready -> Unit
                }
                // Desktop's browser is a native window drawn above dialogs and menus, so it
                // steps aside while one is open.
                val popupOpen = menuOpen || confirmCapture || editLogin || session.pendingSave != null
                val coverPage = session.signIn.overlayVisible || session.error != null ||
                    (graph.platform.isDesktop && popupOpen)
                PortalBrowser(session, hidden = coverPage, modifier = Modifier.fillMaxSize())
                if (session.signIn.overlayVisible) {
                    SigningInOverlay(request.title, portal.icon(), onShowPage = { session.signIn.onTimeout() })
                } else {
                    session.error?.let { message ->
                        ErrorPanel(message, onRetry = { session.error = null; session.handle?.reload() })
                    }
                }
            }
        }
    }

    session.pendingSave?.let { captured ->
        AlertDialog(
            onDismissRequest = { session.pendingSave = null },
            title = { Text("Save login for ${portal.title}?") },
            text = {
                Text(
                    "Username: ${captured.username.ifEmpty { "(empty)" }}\n\n" +
                        "The password is encrypted and kept only on this device. Next time, " +
                        "${portal.title} opens straight on its home page.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    graph.credentials.save(portal, captured)
                    session.pendingSave = null
                    graph.platform.showMessage("Login saved")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { session.pendingSave = null }) { Text("Not now") } },
        )
    }

    if (confirmCapture) {
        AlertDialog(
            onDismissRequest = { confirmCapture = false },
            title = { Text("Save page for debugging?") },
            text = {
                Text(
                    "Saves a copy of this page and the data it loaded to ${graph.platform.files.rootLabel}/${ElmsRepository.ROOT_FOLDER}/debug, " +
                        "so you can send it to the developers.\n\n" +
                        "Passwords, typed text and login tokens are removed. It can still contain what " +
                        "the page shows, like your name, ID and courses, so only share it with people you trust.",
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmCapture = false; session.requestCapture() }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { confirmCapture = false }) { Text("Cancel") } },
        )
    }

    if (editLogin) {
        EditLoginDialog(
            portal = portal,
            initial = graph.credentials.loginFor(portal),
            onDismiss = { editLogin = false },
            onSave = {
                graph.credentials.save(portal, it)
                editLogin = false
                session.signIn.dismissFailure()
                graph.platform.showMessage("Login saved. Reload to sign in with it.")
            },
        )
    }
}

@Composable
private fun SigningInOverlay(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onShowPage: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Signing in to $title…", style = MaterialTheme.typography.titleLarge)
        CircularProgressIndicator()
        Text(
            "Using your saved login",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onShowPage) { Text("Show the page") }
    }
}

@Composable
private fun EnginePreparingPanel(status: BrowserEngineStatus.Preparing) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(status.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        val progress = status.progress
        if (progress == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth(0.6f))
        } else {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(0.6f))
            Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.bodyMedium)
        }
        Text(
            "The built-in browser is set up once, the first time you open a portal.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EngineFailedPanel(message: String, onOpenInBrowser: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.CloudOff, contentDescription = null)
        Text("The built-in browser couldn't start", style = MaterialTheme.typography.titleMedium)
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenInBrowser) { Text("Open in my browser instead") }
    }
}

@Composable
private fun ErrorPanel(message: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(32.dp),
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
