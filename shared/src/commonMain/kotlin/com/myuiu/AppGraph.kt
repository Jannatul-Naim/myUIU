package com.myuiu

import com.myuiu.data.AppSettings
import com.myuiu.data.CredentialStore
import com.myuiu.data.elms.ElmsRepository
import com.myuiu.platform.Platform
import com.myuiu.ui.tools.CgpaState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Creates and holds the app's long-lived objects (manual dependency injection).
 * One instance per app process; screens receive what they need from it.
 */
class AppGraph(val platform: Platform) {
    /** App-wide scope; state changes happen on the main thread. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val credentials = CredentialStore(platform.secureStore)
    val settings = AppSettings(platform.keyValueStore("settings"))
    val cgpa by lazy { CgpaState(platform.keyValueStore("cgpa_calculator")) }
    val elms by lazy { ElmsRepository(platform, credentials, settings, scope, platform::nowMillis) }

    fun close() {
        scope.cancel()
    }
}
