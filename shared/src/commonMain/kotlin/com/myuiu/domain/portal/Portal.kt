package com.myuiu.domain.portal

import io.ktor.http.Url
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Credentials(
    @SerialName("u") val username: String,
    @SerialName("p") val password: String,
)

/** University web portals the app opens in its built-in browser. */
enum class Portal(
    val id: String,
    val title: String,
    val subtitle: String,
    /** Where to land after signing in. */
    val homeUrl: String,
    /** The host whose pages may receive the saved login. */
    val host: String,
) {
    UCAM(
        id = "ucam",
        title = "UCAM",
        subtitle = "Results, grades, registration, accounts",
        homeUrl = "https://ucam.uiu.ac.bd/",
        host = "ucam.uiu.ac.bd",
    ),
    UCAM_CLOUD(
        id = "ucam_cloud",
        title = "UCAM Cloud",
        subtitle = "Course advising and section selection",
        homeUrl = "https://uiu.ucamcloud.com/console",
        host = "uiu.ucamcloud.com",
    ),
    ELMS(
        id = "elms",
        title = "ELMS",
        subtitle = "Courses, lecture files, assignments, quizzes",
        homeUrl = "https://elms.uiu.ac.bd/my/",
        host = "elms.uiu.ac.bd",
    ),
    WEBSITE(
        id = "website",
        title = "UIU Website",
        subtitle = "Notices, academic calendar, news",
        homeUrl = "https://www.uiu.ac.bd/",
        host = "www.uiu.ac.bd",
    );

    /** Origin allowed to talk to the login bridge, e.g. "https://elms.uiu.ac.bd". */
    val origin: String get() = "https://$host"

    /** The public website has no student login. */
    val supportsLogin: Boolean get() = this != WEBSITE

    /**
     * Single-page apps draw their login form with JavaScript after the page loads,
     * so the login script waits longer before deciding a page has no login form.
     */
    val isSinglePageApp: Boolean get() = this == UCAM_CLOUD

    companion object {
        fun fromId(id: String?): Portal? = entries.firstOrNull { it.id == id }
        val withLogin: List<Portal> get() = entries.filter { it.supportsLogin }

        const val SECTION_SELECTION_URL = "https://uiu.ucamcloud.com/console/section-select"
    }
}

/** What to open: a portal, optionally at a specific page. */
data class PortalRequest(
    val portal: Portal,
    val url: String = portal.homeUrl,
    val title: String = portal.title,
)

object PortalHosts {
    /** Hosts that stay inside the app; everything else opens in the system browser. */
    fun isInApp(url: String): Boolean {
        if (!url.startsWith("https://") && !url.startsWith("http://")) return false
        val host = hostOf(url) ?: return false
        return host == "uiu.ac.bd" ||
            host.endsWith(".uiu.ac.bd") ||
            host == "ucamcloud.com" ||
            host.endsWith(".ucamcloud.com") ||
            // Microsoft 365 sign-in, used for UIU accounts.
            host == "login.microsoftonline.com" ||
            host == "login.live.com"
    }

    fun hostOf(url: String): String? = runCatching { Url(url).host.lowercase() }.getOrNull()
        ?.takeIf { it.isNotEmpty() }

    fun isPortalPage(portal: Portal, url: String?): Boolean =
        url != null && url.startsWith("https://") && hostOf(url) == portal.host

    /** Same page, ignoring query, fragment and a trailing slash. */
    fun samePage(a: String?, b: String?): Boolean {
        fun norm(u: String?) = u?.substringBefore('#')?.substringBefore('?')?.trimEnd('/')?.lowercase()
        return a != null && b != null && norm(a) == norm(b)
    }
}
