package com.myuiu.platform

import android.content.ActivityNotFoundException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebStorage
import android.widget.Toast
import androidx.core.content.FileProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.copyTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidPlatform(private val context: Context) : Platform {
    override val name = "Android"
    override val isDesktop = false

    override fun keyValueStore(name: String): KeyValueStore = PrefsStore(context, name)
    override val secureStore: SecureStore by lazy { KeystoreSecureStore(context) }
    override val appData: AppDataStore = object : AppDataStore {
        override fun readText(name: String): String? = File(context.filesDir, name).takeIf { it.exists() }?.readText()
        override fun writeText(name: String, text: String) {
            val tmp = File(context.filesDir, "$name.tmp")
            tmp.writeText(text)
            tmp.renameTo(File(context.filesDir, name))
        }
    }
    override val files: FileSaver by lazy { AndroidFileSaver(context) }
    override val http: HttpClient by lazy {
        HttpClient(OkHttp) {
            install(UserAgent) { agent = "myUIU-Android" }
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 60_000
            }
        }
    }

    override fun openInBrowser(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            showMessage("No app can open this link")
        }
    }

    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun isUnmeteredNetwork(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    override fun showMessage(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    override fun clearBrowserData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
    }
}

private class PrefsStore(context: Context, name: String) : KeyValueStore {
    private val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putString(key: String, value: String?) {
        prefs.edit().apply { if (value == null) remove(key) else putString(key, value) }.apply()
    }
    override fun getBoolean(key: String, default: Boolean) = prefs.getBoolean(key, default)
    override fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }
}

/**
 * AES-256-GCM with a key held in the Android Keystore (secure hardware where
 * available). Same file, key alias and format as app version 1.0.
 */
private class KeystoreSecureStore(context: Context) : SecureStore {
    private val prefs = context.getSharedPreferences("credentials", Context.MODE_PRIVATE)

    override fun get(key: String): String? {
        val stored = prefs.getString(key, null) ?: return null
        return try {
            decrypt(stored)
        } catch (e: Exception) {
            // Key was reset (e.g. screen lock removed) or data is corrupt: forget it.
            remove(key)
            null
        }
    }

    override fun put(key: String, value: String) {
        prefs.edit().putString(key, encrypt(value)).apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    override fun contains(key: String) = prefs.contains(key)

    private fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        return Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, bytes, 0, IV_SIZE))
        return String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE), Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "myuiu_credentials_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_SIZE = 12
        const val TAG_BITS = 128
    }
}

/**
 * Android 10+: public Downloads/myUIU/… through MediaStore (no permission needed).
 * Android 8–9: the app's own Downloads folder (visible over USB, no permission needed).
 */
private class AndroidFileSaver(private val context: Context) : FileSaver {
    override val rootLabel = "Downloads"

    override suspend fun save(request: SaveRequest, body: ByteReadChannel): SavedFile = withContext(Dispatchers.IO) {
        write(request) { out -> body.copyTo(out) }
    }

    override suspend fun saveText(request: SaveRequest, text: String): SavedFile = withContext(Dispatchers.IO) {
        write(request) { out -> out.write(text.toByteArray(Charsets.UTF_8)) }
    }

    private suspend fun write(request: SaveRequest, writer: suspend (java.io.OutputStream) -> Unit): SavedFile {
        val relative = request.folders.joinToString("/")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, request.fileName)
                request.mimeType?.let { put(MediaStore.Downloads.MIME_TYPE, it) }
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$relative")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Couldn't create the file")
            try {
                resolver.openOutputStream(uri)?.use { writer(it) } ?: error("Couldn't write the file")
                resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            return SavedFile(uri.toString(), "Downloads/$relative/${request.fileName}")
        }
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), relative).apply { mkdirs() }
        val file = File(dir, request.fileName)
        file.outputStream().use { writer(it) }
        return SavedFile(file.absolutePath, "Android/data/${context.packageName}/files/Download/$relative/${request.fileName}")
    }

    override fun exists(file: SavedFile): Boolean =
        if (file.location.startsWith("content://")) {
            runCatching {
                context.contentResolver.query(Uri.parse(file.location), arrayOf(MediaStore.MediaColumns._ID), null, null, null)
                    ?.use { it.count > 0 } ?: false
            }.getOrDefault(false)
        } else {
            File(file.location).exists()
        }

    override fun delete(file: SavedFile) {
        if (file.location.startsWith("content://")) {
            runCatching { context.contentResolver.delete(Uri.parse(file.location), null, null) }
        } else {
            File(file.location).delete()
        }
    }

    override fun open(file: SavedFile, mimeType: String?): Boolean {
        val uri = if (file.location.startsWith("content://")) {
            Uri.parse(file.location)
        } else {
            FileProvider.getUriForFile(context, "${context.packageName}.files", File(file.location))
        }
        val type = mimeType
            ?: context.contentResolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.displayPath.substringAfterLast('.', "").lowercase())
            ?: "*/*"
        return try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }
}
