package com.myuiu.app.data

/** University web portals the app opens in its built-in browser. */
enum class Portal(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
) {
    UCAM(
        id = "ucam",
        title = "UCAM",
        subtitle = "Results, grades, registration, accounts",
        url = "https://ucam.uiu.ac.bd/",
    ),
    UCAM_CLOUD(
        id = "ucam_cloud",
        title = "UCAM Cloud",
        subtitle = "Section selection and student services",
        url = "https://ucamcloud.uiu.ac.bd/",
    ),
    ELMS(
        id = "elms",
        title = "ELMS",
        subtitle = "Courses, lecture files, assignments, quizzes",
        url = "https://elms.uiu.ac.bd/",
    ),
    WEBSITE(
        id = "website",
        title = "UIU Website",
        subtitle = "Notices, academic calendar, news",
        url = "https://www.uiu.ac.bd/",
    );

    val host: String get() = android.net.Uri.parse(url).host.orEmpty()

    /** Origin allowed to talk to the login bridge, e.g. "https://elms.uiu.ac.bd". */
    val origin: String get() = "https://$host"

    /** The public website has no student login, so nothing is saved for it. */
    val supportsLogin: Boolean get() = this != WEBSITE

    companion object {
        fun fromId(id: String?): Portal? = entries.firstOrNull { it.id == id }
        val withLogin: List<Portal> get() = entries.filter { it.supportsLogin }
    }
}
