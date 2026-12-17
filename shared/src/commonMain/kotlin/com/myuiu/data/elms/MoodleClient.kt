package com.myuiu.data.elms

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.encodeURLParameter
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** An error reported by ELMS, e.g. errorcode "invalidlogin" or "invalidtoken". */
class MoodleException(val errorCode: String?, message: String) : Exception(message)

/**
 * Talks to ELMS through Moodle's official mobile web service (the same API the
 * Moodle mobile app uses). UIU has it enabled ("enablemobilewebservice": 1).
 */
class MoodleClient(
    private val http: HttpClient,
    val baseUrl: String = "https://elms.uiu.ac.bd",
) {
    internal val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** Exchanges a username and password for a web service token. */
    suspend fun login(username: String, password: String): String {
        val text = http.submitForm(
            url = "$baseUrl/login/token.php",
            formParameters = Parameters.build {
                append("username", username)
                append("password", password)
                append("service", "moodle_mobile_app")
            },
        ).bodyAsText()
        val obj = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
            ?: throw MoodleException(null, "ELMS sent an unexpected reply. Is the site down?")
        obj.str("token")?.let { return it }
        throw MoodleException(obj.str("errorcode"), obj.str("error") ?: "Couldn't sign in to ELMS")
    }

    /** Calls one web service function; array parameters use Moodle's `name[0]=…` form. */
    suspend fun call(token: String, function: String, params: List<Pair<String, String>> = emptyList()): JsonElement {
        val text = http.submitForm(
            url = "$baseUrl/webservice/rest/server.php",
            formParameters = Parameters.build {
                append("wstoken", token)
                append("wsfunction", function)
                append("moodlewsrestformat", "json")
                params.forEach { (k, v) -> append(k, v) }
            },
        ).bodyAsText()
        val element = runCatching { json.parseToJsonElement(text) }.getOrElse {
            throw MoodleException(null, "ELMS sent an unexpected reply to $function")
        }
        if (element is JsonObject && element["exception"] != null) {
            throw MoodleException(element.str("errorcode"), element.str("message") ?: "ELMS error in $function")
        }
        return element
    }

    suspend fun siteInfo(token: String): SiteInfo =
        json.decodeFromJsonElement(SiteInfo.serializer(), call(token, "core_webservice_get_site_info"))

    /** Courses of the current trimester ("in progress" on the ELMS dashboard). */
    suspend fun currentCourses(token: String, userId: Long, nowSeconds: Long): List<MoodleCourse> {
        return try {
            val el = call(
                token,
                "core_course_get_enrolled_courses_by_timeline_classification",
                listOf("classification" to "inprogress", "limit" to "0"),
            )
            json.decodeFromJsonElement(TimelineCourses.serializer(), el).courses
        } catch (e: MoodleException) {
            // Older sites: filter all enrolled courses by their dates.
            val el = call(token, "core_enrol_get_users_courses", listOf("userid" to userId.toString()))
            json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(MoodleCourse.serializer()), el)
                .filter { c ->
                    (c.startdate == 0L || c.startdate <= nowSeconds) && (c.enddate == 0L || c.enddate >= nowSeconds)
                }
        }
    }

    suspend fun courseContents(token: String, courseId: Long): List<CourseSection> {
        val el = call(token, "core_course_get_contents", listOf("courseid" to courseId.toString()))
        return json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(CourseSection.serializer()), el)
    }

    suspend fun pages(token: String, courseIds: List<Long>): List<MoodlePage> {
        val el = call(token, "mod_page_get_pages_by_courses", courseIds.arrayParams("courseids"))
        return json.decodeFromJsonElement(PagesResponse.serializer(), el).pages
    }

    suspend fun forums(token: String, courseIds: List<Long>): List<MoodleForum> {
        val el = call(token, "mod_forum_get_forums_by_courses", courseIds.arrayParams("courseids"))
        return json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(MoodleForum.serializer()), el)
    }

    suspend fun discussions(token: String, forumId: Long): List<MoodleDiscussion> {
        val el = try {
            call(
                token,
                "mod_forum_get_forum_discussions",
                listOf("forumid" to forumId.toString(), "page" to "0", "perpage" to "50"),
            )
        } catch (e: MoodleException) {
            call(
                token,
                "mod_forum_get_forum_discussions_paginated",
                listOf("forumid" to forumId.toString(), "page" to "0", "perpage" to "50"),
            )
        }
        return json.decodeFromJsonElement(DiscussionsResponse.serializer(), el).discussions
    }

    suspend fun assignments(token: String, courseIds: List<Long>): List<AssignCourse> {
        val el = call(token, "mod_assign_get_assignments", courseIds.arrayParams("courseids"))
        return json.decodeFromJsonElement(AssignmentsResponse.serializer(), el).courses
    }

    /** Moodle file URLs need the token to download outside the browser. */
    fun authorizedFileUrl(fileUrl: String, token: String): String =
        fileUrl + (if ('?' in fileUrl) "&" else "?") + "token=" + token.encodeURLParameter()

    private fun List<Long>.arrayParams(name: String) = mapIndexed { i, id -> "$name[$i]" to id.toString() }

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull
}

@Serializable
data class SiteInfo(val userid: Long, val fullname: String = "", val username: String = "")

@Serializable
data class TimelineCourses(val courses: List<MoodleCourse> = emptyList())

@Serializable
data class MoodleCourse(
    val id: Long,
    val fullname: String = "",
    val shortname: String = "",
    val startdate: Long = 0,
    val enddate: Long = 0,
)

@Serializable
data class CourseSection(
    val id: Long = 0,
    val name: String = "",
    val summary: String = "",
    val modules: List<CourseModule> = emptyList(),
)

@Serializable
data class CourseModule(
    val id: Long = 0,
    val name: String = "",
    val modname: String = "",
    val url: String? = null,
    val description: String? = null,
    val uservisible: Boolean = true,
    val contents: List<ModuleContent> = emptyList(),
)

/** A file (or for mod_url, a link) inside a module, post or assignment. */
@Serializable
data class ModuleContent(
    val type: String = "file",
    val filename: String = "",
    val filepath: String? = null,
    val filesize: Long = 0,
    val fileurl: String = "",
    val timemodified: Long = 0,
    val mimetype: String? = null,
)

@Serializable
data class PagesResponse(val pages: List<MoodlePage> = emptyList())

@Serializable
data class MoodlePage(
    val coursemodule: Long = 0,
    val course: Long = 0,
    val name: String = "",
    val intro: String = "",
    val content: String = "",
)

@Serializable
data class MoodleForum(
    val id: Long,
    val course: Long = 0,
    val type: String = "",
    val name: String = "",
)

@Serializable
data class DiscussionsResponse(val discussions: List<MoodleDiscussion> = emptyList())

@Serializable
data class MoodleDiscussion(
    val id: Long = 0,
    val discussion: Long = 0,
    val name: String = "",
    val subject: String = "",
    val message: String = "",
    val timemodified: Long = 0,
    val attachments: List<ModuleContent> = emptyList(),
)

@Serializable
data class AssignmentsResponse(val courses: List<AssignCourse> = emptyList())

@Serializable
data class AssignCourse(val id: Long, val assignments: List<MoodleAssignment> = emptyList())

@Serializable
data class MoodleAssignment(
    val id: Long = 0,
    val cmid: Long = 0,
    val name: String = "",
    val intro: String = "",
    @SerialName("introattachments") val attachments: List<ModuleContent> = emptyList(),
)
