package com.myuiu.platform

import io.ktor.client.HttpClient
import io.ktor.utils.io.ByteReadChannel
import kotlinx.serialization.Serializable

/**
 * Everything the shared code needs from the operating system.
 *
 * Android and desktop each provide one implementation; shared code never touches
 * platform APIs directly, which keeps it testable and ready for iOS later.
 */
interface Platform {
    /** "Android" or "Windows"/"macOS"/"Linux". */
    val name: String
    val isDesktop: Boolean

    /** Small named preference files (settings, calculator inputs). */
    fun keyValueStore(name: String): KeyValueStore

    /** Encrypted storage for passwords and tokens, bound to this device/user. */
    val secureStore: SecureStore

    /** Private app files (e.g. the ELMS library index). */
    val appData: AppDataStore

    /** Where downloaded course files go (the user's Downloads/myUIU folder). */
    val files: FileSaver

    /** Shared HTTP client (OkHttp engine on JVM platforms). */
    val http: HttpClient

    fun openInBrowser(url: String)

    /** Wall-clock time in epoch milliseconds. */
    fun nowMillis(): Long

    /** True on Wi-Fi/ethernet (or always on desktop). */
    fun isUnmeteredNetwork(): Boolean

    /** Short non-blocking message (toast on Android, notification text on desktop). */
    fun showMessage(message: String)

    /** Sign out of every portal: clears browser cookies and site storage. */
    fun clearBrowserData()
}

interface KeyValueStore {
    fun getString(key: String): String?
    fun putString(key: String, value: String?)
    fun getBoolean(key: String, default: Boolean): Boolean
    fun putBoolean(key: String, value: Boolean)
}

interface SecureStore {
    fun get(key: String): String?
    fun put(key: String, value: String)
    fun remove(key: String)
    fun contains(key: String): Boolean
}

interface AppDataStore {
    fun readText(name: String): String?
    fun writeText(name: String, text: String)
}

/** A file saved to the user's storage. [location] is a content URI or absolute path. */
@Serializable
data class SavedFile(val location: String, val displayPath: String)

data class SaveRequest(
    /** Folders under Downloads, e.g. ["myUIU", "CSE 2215", "Week 1"]. */
    val folders: List<String>,
    val fileName: String,
    val mimeType: String?,
)

interface FileSaver {
    /** Human-readable root, e.g. "Downloads/myUIU". */
    val rootLabel: String
    suspend fun save(request: SaveRequest, body: ByteReadChannel): SavedFile
    /** Saves a small text file (debug captures). */
    suspend fun saveText(request: SaveRequest, text: String): SavedFile
    fun exists(file: SavedFile): Boolean
    fun delete(file: SavedFile)
    /** Opens the file in the default app. Returns false if nothing can open it. */
    fun open(file: SavedFile, mimeType: String?): Boolean
}
