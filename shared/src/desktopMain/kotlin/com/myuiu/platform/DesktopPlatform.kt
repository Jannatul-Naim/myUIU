package com.myuiu.platform

import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Shell32Util
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class DesktopOs { WINDOWS, MAC, LINUX;
    companion object {
        val current: DesktopOs = System.getProperty("os.name").orEmpty().lowercase().let {
            when {
                it.contains("win") -> WINDOWS
                it.contains("mac") -> MAC
                else -> LINUX
            }
        }
    }
}

class DesktopPlatform(
    /** Per-user data folder, e.g. %APPDATA%\myUIU. */
    val dataDir: File = defaultDataDir(),
) : Platform {
    override val name: String = when (DesktopOs.current) {
        DesktopOs.WINDOWS -> "Windows"
        DesktopOs.MAC -> "macOS"
        DesktopOs.LINUX -> "Linux"
    }
    override val isDesktop = true

    init {
        dataDir.mkdirs()
    }

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Messages for the window's snackbar. */
    val messages: SharedFlow<String> = _messages

    override fun keyValueStore(name: String): KeyValueStore = PropertiesStore(File(dataDir, "prefs/$name.properties"))

    override val secureStore: SecureStore by lazy {
        val file = File(dataDir, "secure/credentials.properties")
        if (DesktopOs.current == DesktopOs.WINDOWS) EncryptedPropertiesStore(file, DpapiCipher) else EncryptedPropertiesStore(file, FileKeyCipher(File(dataDir, "secure/key.bin")))
    }

    override val appData: AppDataStore = object : AppDataStore {
        override fun readText(name: String): String? = File(dataDir, name).takeIf { it.exists() }?.readText()
        override fun writeText(name: String, text: String) = atomicWrite(File(dataDir, name), text.toByteArray())
    }

    override val files: FileSaver by lazy { DesktopFileSaver(downloadsDir()) }

    override val http: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(UserAgent) { agent = "myUIU-Desktop" }
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 60_000
            }
        }
    }

    override fun openInBrowser(url: String) {
        val ok = runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI(url)); true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!ok) showMessage("Couldn't open your browser")
    }

    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun isUnmeteredNetwork(): Boolean = true

    override fun showMessage(message: String) {
        _messages.tryEmit(message)
    }

    override fun clearBrowserData() {
        BrowserEngine.clearSiteData()
    }

    companion object {
        fun defaultDataDir(): File = when (DesktopOs.current) {
            DesktopOs.WINDOWS -> File(System.getenv("APPDATA") ?: System.getProperty("user.home"), "myUIU")
            DesktopOs.MAC -> File(System.getProperty("user.home"), "Library/Application Support/myUIU")
            DesktopOs.LINUX -> File(
                System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: (System.getProperty("user.home") + "/.local/share"),
                "myUIU",
            )
        }

        /** The user's Downloads folder, even if they moved it (Windows known folder). */
        fun downloadsDir(): File {
            if (DesktopOs.current == DesktopOs.WINDOWS) {
                runCatching { Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Downloads) }
                    .getOrNull()?.let { return File(it) }
            }
            return File(System.getProperty("user.home"), "Downloads")
        }

        internal fun atomicWrite(file: File, bytes: ByteArray) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeBytes(bytes)
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
    }
}

private class PropertiesStore(private val file: File) : KeyValueStore {
    private val props = Properties().apply { if (file.exists()) file.inputStream().use { load(it) } }

    @Synchronized override fun getString(key: String): String? = props.getProperty(key)

    @Synchronized override fun putString(key: String, value: String?) {
        if (value == null) props.remove(key) else props.setProperty(key, value)
        save()
    }

    @Synchronized override fun getBoolean(key: String, default: Boolean): Boolean =
        props.getProperty(key)?.toBooleanStrictOrNull() ?: default

    @Synchronized override fun putBoolean(key: String, value: Boolean) {
        props.setProperty(key, value.toString())
        save()
    }

    private fun save() {
        val out = java.io.ByteArrayOutputStream()
        props.store(out, null)
        DesktopPlatform.atomicWrite(file, out.toByteArray())
    }
}

internal interface BytesCipher {
    fun encrypt(plain: ByteArray): ByteArray
    fun decrypt(data: ByteArray): ByteArray
}

/**
 * Windows Data Protection API: encrypted with a key tied to the Windows user account,
 * so the file is useless on another PC or to another user.
 */
internal object DpapiCipher : BytesCipher {
    override fun encrypt(plain: ByteArray): ByteArray = Crypt32Util.cryptProtectData(plain)
    override fun decrypt(data: ByteArray): ByteArray = Crypt32Util.cryptUnprotectData(data)
}

/**
 * Fallback for macOS/Linux until Keychain/libsecret support lands: AES-GCM with a
 * random key in a file only this user can read.
 */
internal class FileKeyCipher(private val keyFile: File) : BytesCipher {
    private val key: SecretKeySpec by lazy {
        if (!keyFile.exists()) {
            keyFile.parentFile?.mkdirs()
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            DesktopPlatform.atomicWrite(keyFile, bytes)
            runCatching { Files.setPosixFilePermissions(keyFile.toPath(), PosixFilePermissions.fromString("rw-------")) }
        }
        SecretKeySpec(keyFile.readBytes(), "AES")
    }

    override fun encrypt(plain: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(plain)
    }

    override fun decrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, 12))
        return cipher.doFinal(data, 12, data.size - 12)
    }
}

internal class EncryptedPropertiesStore(file: File, private val cipher: BytesCipher) : SecureStore {
    private val store = PropertiesStore(file)

    override fun get(key: String): String? {
        val stored = store.getString(key) ?: return null
        return try {
            String(cipher.decrypt(Base64.getDecoder().decode(stored)), Charsets.UTF_8)
        } catch (e: Exception) {
            remove(key)
            null
        }
    }

    override fun put(key: String, value: String) {
        store.putString(key, Base64.getEncoder().encodeToString(cipher.encrypt(value.toByteArray(Charsets.UTF_8))))
    }

    override fun remove(key: String) = store.putString(key, null)

    override fun contains(key: String) = store.getString(key) != null
}

/** Saves into the user's Downloads folder, e.g. Downloads\myUIU\CSE 2215\…. */
internal class DesktopFileSaver(private val downloads: File) : FileSaver {
    override val rootLabel = "Downloads"

    override suspend fun save(request: SaveRequest, body: ByteReadChannel): SavedFile = withContext(Dispatchers.IO) {
        val target = target(request)
        val tmp = File(target.parentFile, target.name + ".part")
        try {
            tmp.outputStream().use { body.copyTo(it) }
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
        saved(target, request)
    }

    override suspend fun saveText(request: SaveRequest, text: String): SavedFile = withContext(Dispatchers.IO) {
        val target = target(request)
        target.writeText(text)
        saved(target, request)
    }

    private fun target(request: SaveRequest): File {
        val dir = request.folders.fold(downloads) { parent, name -> File(parent, name) }
        dir.mkdirs()
        return File(dir, request.fileName)
    }

    private fun saved(file: File, request: SaveRequest) =
        SavedFile(file.absolutePath, (listOf("Downloads") + request.folders + request.fileName).joinToString("/"))

    override fun exists(file: SavedFile) = File(file.location).exists()

    override fun delete(file: SavedFile) {
        File(file.location).delete()
    }

    override fun open(file: SavedFile, mimeType: String?): Boolean = runCatching {
        Desktop.getDesktop().open(File(file.location)); true
    }.getOrDefault(false)
}
