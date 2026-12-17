package com.myuiu.platform

import com.myuiu.ui.BrowserEngineStatus
import dev.datlag.kcef.KCEF
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.cef.network.CefCookieManager
import java.io.File

/**
 * The desktop's built-in Chromium (JetBrains JCEF through KCEF).
 *
 * It is downloaded into the app's data folder the first time myUIU starts (about
 * 100 MB, once), then reused. Call [start] once at launch and [dispose] on exit.
 */
object BrowserEngine {
    private val _status = MutableStateFlow<BrowserEngineStatus>(
        BrowserEngineStatus.Preparing("Starting the built-in browser…", null),
    )
    val status: StateFlow<BrowserEngineStatus> = _status

    private var started = false
    private lateinit var dataDir: File

    private val clearMarker get() = File(dataDir, "browser-data.clear")
    private val cacheDir get() = File(dataDir, "browser-data")

    fun start(dataDir: File, scope: CoroutineScope) {
        if (started) return
        started = true
        this.dataDir = dataDir
        scope.launch(Dispatchers.IO) {
            // "Sign out" asked to wipe site storage (UCAM Cloud keeps its login there).
            if (clearMarker.exists()) {
                cacheDir.deleteRecursively()
                clearMarker.delete()
            }
            var firstError: Throwable? = null
            try {
                KCEF.init(
                    builder = {
                        val installDir = File(dataDir, "browser")
                        installDir(installDir)
                        // Pinned runtime that matches the bundled JCEF classes, downloaded straight
                        // from JetBrains (no GitHub API, no surprise upgrades).
                        runtimeUrl()?.let { url -> download { custom(url) } }
                        progress {
                            onLocating { set("Looking for the built-in browser…", null) }
                            onDownloading { set("Downloading the built-in browser (one time only)…", (it / 100f).coerceIn(0f, 1f)) }
                            onExtracting { set("Unpacking the built-in browser…", null) }
                            onInstall { set("Installing the built-in browser…", null) }
                            onInitializing { set("Starting the built-in browser…", null) }
                            onInitialized { _status.value = BrowserEngineStatus.Ready }
                        }
                        settings {
                            cachePath = cacheDir.absolutePath
                            persistSessionCookies = true
                        }
                        // KCEF only hands its args to Chromium on macOS; elsewhere they must
                        // come through the app handler's command line.
                        val switches = listOf(
                            // The page keeps working while hidden behind the "Signing in…" screen.
                            "--disable-background-timer-throttling",
                            "--disable-renderer-backgrounding",
                        ) + locationSwitches(installDir)
                        addArgs(*switches.toTypedArray())
                        appHandler(KCEF.AppHandler(switches.toTypedArray()))
                    },
                    onError = { error ->
                        if (firstError == null) firstError = error
                        _status.value = BrowserEngineStatus.Failed(describe(firstError ?: error))
                    },
                    onRestartRequired = {
                        // KCEF also asks for a restart after a failed install; show the real cause then.
                        _status.value = BrowserEngineStatus.Failed(
                            firstError?.let(::describe) ?: "Restart myUIU to finish setting up the built-in browser.",
                        )
                    },
                )
            } catch (e: Throwable) {
                _status.value = BrowserEngineStatus.Failed(e.message ?: e.toString())
            }
        }
    }

    /** JetBrains Runtime with JCEF that KCEF 2025.03.23 was built against. */
    private const val JBR_VERSION = "17.0.14"
    private const val JBR_BUILD = "b1367.22"

    private fun runtimeUrl(): String? {
        val arch = System.getProperty("os.arch").orEmpty().lowercase()
        val cpu = if (arch == "aarch64" || arch == "arm64") "aarch64" else "x64"
        val os = when (DesktopOs.current) {
            DesktopOs.WINDOWS -> "windows"
            DesktopOs.MAC -> "osx"
            DesktopOs.LINUX -> "linux"
        }
        return "https://cache-redirector.jetbrains.com/intellij-jbr/jbr_jcef-$JBR_VERSION-$os-$cpu-$JBR_BUILD.tar.gz"
    }

    /**
     * The JetBrains runtime ignores the folder paths in CefSettings and looks next to the
     * app's own Java runtime instead. Chromium's command-line switches take priority, so the
     * downloaded helper, resources and translations are pointed to explicitly (KCEF already
     * does this on macOS).
     */
    private fun locationSwitches(installDir: File): List<String> {
        if (DesktopOs.current == DesktopOs.MAC) return emptyList()
        val helper = if (DesktopOs.current == DesktopOs.WINDOWS) "jcef_helper.exe" else "jcef_helper"
        val switches = mutableListOf(
            "--browser-subprocess-path=${File(installDir, helper).absolutePath}",
            "--resources-dir-path=${installDir.absolutePath}",
            "--locales-dir-path=${File(installDir, "locales").absolutePath}",
        )
        // Chromium refuses to start its sandbox as root (only happens in containers/CI on Linux).
        if (DesktopOs.current == DesktopOs.LINUX && System.getProperty("user.name") == "root") switches += "--no-sandbox"
        return switches
    }

    private fun describe(error: Throwable?): String {
        val cause = generateSequence(error) { it.cause }.lastOrNull()
        val text = listOfNotNull(error?.message ?: error?.javaClass?.simpleName, cause?.takeIf { it !== error }?.message)
            .distinct().joinToString(": ")
        return text.ifBlank { "Unknown error" } + "\nCheck your internet connection and open the portal again after restarting myUIU."
    }

    private fun set(message: String, progress: Float?) {
        _status.value = BrowserEngineStatus.Preparing(message, progress)
    }

    /** Signs out of every portal: cookies now, site storage on next start. */
    fun clearSiteData() {
        if (_status.value == BrowserEngineStatus.Ready) {
            runCatching { CefCookieManager.getGlobalManager()?.deleteCookies("", "") }
        }
        if (started) runCatching { clearMarker.createNewFile() }
    }

    fun dispose() {
        if (started) runCatching { KCEF.disposeBlocking() }
    }
}
