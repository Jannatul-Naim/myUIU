package com.myuiu.data

import com.myuiu.domain.portal.Credentials
import com.myuiu.domain.portal.Portal
import com.myuiu.platform.KeyValueStore
import com.myuiu.platform.SecureStore
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

/**
 * Saved portal logins. Values are encrypted by the platform [SecureStore].
 * The stored format ({"u":..,"p":..} per portal id) matches app version 1.0,
 * so logins saved before an update keep working.
 */
class CredentialStore(private val secure: SecureStore) {

    fun save(portal: Portal, credentials: Credentials) {
        secure.put(portal.id, json.encodeToString(Credentials.serializer(), credentials))
        if (portal == Portal.ELMS) secure.remove(ELMS_TOKEN)
    }

    fun load(portal: Portal): Credentials? {
        val text = secure.get(portal.id) ?: return null
        return runCatching { json.decodeFromString(Credentials.serializer(), text) }.getOrNull()
    }

    /** UCAM Cloud uses the same UIU ID and password as UCAM, so fall back to it. */
    fun loginFor(portal: Portal): Credentials? =
        load(portal) ?: if (portal == Portal.UCAM_CLOUD) load(Portal.UCAM) else null

    fun hasSaved(portal: Portal): Boolean = secure.contains(portal.id)

    fun delete(portal: Portal) {
        secure.remove(portal.id)
        if (portal == Portal.ELMS) secure.remove(ELMS_TOKEN)
    }

    var elmsToken: String?
        get() = secure.get(ELMS_TOKEN)
        set(value) = if (value == null) secure.remove(ELMS_TOKEN) else secure.put(ELMS_TOKEN, value)

    private companion object {
        const val ELMS_TOKEN = "elms_token"
    }
}

class AppSettings(private val store: KeyValueStore) {
    /** Ask "Save password?" after signing in to a portal. */
    var offerToSavePasswords: Boolean
        get() = store.getBoolean("offer_save_passwords", true)
        set(value) = store.putBoolean("offer_save_passwords", value)

    /** Sign in automatically with the saved login and open the home page. */
    var autoSignIn: Boolean
        get() = store.getBoolean("auto_sign_in_v2", true)
        set(value) = store.putBoolean("auto_sign_in_v2", value)

    /** Download new ELMS files automatically after each scan. */
    var elmsAutoDownload: Boolean
        get() = store.getBoolean("elms_auto_download", false)
        set(value) = store.putBoolean("elms_auto_download", value)

    /** Only auto-download on Wi-Fi (Android). */
    var elmsWifiOnly: Boolean
        get() = store.getBoolean("elms_wifi_only", true)
        set(value) = store.putBoolean("elms_wifi_only", value)
}
