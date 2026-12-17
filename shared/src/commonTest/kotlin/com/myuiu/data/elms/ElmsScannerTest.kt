package com.myuiu.data.elms

import com.myuiu.domain.elms.ItemKind
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.forms.FormDataContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Runs a whole scan against a fake ELMS (Moodle web service) and Google Drive. */
class ElmsScannerTest {
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val html = headersOf(HttpHeaders.ContentType, "text/html")
    private val calls = mutableListOf<String>()

    private val engine = MockEngine { request ->
        val url = request.url.toString()
        if (url.startsWith("https://drive.google.com/embeddedfolderview")) {
            val body = if (url.contains("PUBLICFOLDER1")) {
                """<div class="flip-entries"><div class="flip-entry" id="entry-INFOLDERFILE1">
                   <a href="https://drive.google.com/file/d/INFOLDERFILE1/view"><div class="flip-entry-title">Lab 1.pdf</div></a></div></div>"""
            } else {
                "<html>Sign in</html>"
            }
            return@MockEngine respond(body, HttpStatusCode.OK, html)
        }
        val form = (request.body as FormDataContent).formData
        val function = form["wsfunction"]!!
        calls += function
        val reply = when (function) {
            "core_webservice_get_site_info" -> """{"userid": 7, "fullname": "Test Student", "username": "011"}"""
            "core_course_get_enrolled_courses_by_timeline_classification" -> {
                assertEquals("inprogress", form["classification"])
                """{"courses": [{"id": 11, "fullname": "Data Structures &amp; Algorithms", "shortname": "CSE 2215 (A)"}], "nextoffset": 1}"""
            }
            "core_course_get_contents" -> """[
                {"id": 1, "name": "Week 1", "summary": "<p><a href=\"https://drive.google.com/drive/folders/PUBLICFOLDER1?usp=sharing\">Lab files</a></p>",
                 "modules": [
                   {"id": 101, "name": "Lecture 1", "modname": "resource", "uservisible": true,
                    "contents": [{"type": "file", "filename": "lecture1.pdf", "filesize": 2048,
                      "fileurl": "https://elms.uiu.ac.bd/webservice/pluginfile.php/5/mod_resource/content/1/lecture1.pdf?forcedownload=1",
                      "timemodified": 1700000000, "mimetype": "application/pdf"}]},
                   {"id": 102, "name": "Hidden", "modname": "resource", "uservisible": false,
                    "contents": [{"type": "file", "filename": "secret.pdf", "fileurl": "https://elms.uiu.ac.bd/x/secret.pdf"}]},
                   {"id": 103, "name": "Slides on Drive", "modname": "url",
                    "contents": [{"type": "url", "filename": "Slides", "fileurl": "https://docs.google.com/presentation/d/SLIDESDECK01/edit"}]},
                   {"id": 104, "name": "Lab sheets", "modname": "folder",
                    "contents": [{"type": "file", "filename": "sheet.docx", "filepath": "/week1/",
                      "fileurl": "https://elms.uiu.ac.bd/webservice/pluginfile.php/6/mod_folder/content/0/week1/sheet.docx?forcedownload=1"}]},
                   {"id": 105, "name": "Private notes", "modname": "url",
                    "contents": [{"type": "url", "fileurl": "https://drive.google.com/drive/folders/PRIVATEFOLDER1"}]}
                 ]}
              ]"""
            "mod_page_get_pages_by_courses" -> """{"pages": [{"course": 11, "name": "Reading", "intro": "", "content": "See https://docs.google.com/document/d/READINGDOC01/edit"}]}"""
            "mod_assign_get_assignments" -> """{"courses": [{"id": 11, "assignments": [{"name": "Assignment 1", "intro": "",
                "introattachments": [{"filename": "a1.pdf", "fileurl": "https://elms.uiu.ac.bd/webservice/pluginfile.php/9/mod_assign/introattachment/0/a1.pdf"}]}]}]}"""
            "mod_forum_get_forums_by_courses" -> """[{"id": 900, "course": 11, "type": "news", "name": "Announcements"}, {"id": 901, "course": 11, "type": "general"}]"""
            "mod_forum_get_forum_discussions" -> """{"discussions": [{"name": "Quiz 1 syllabus", "message": "<a href=\"https://drive.google.com/file/d/QUIZFILE0001/view\">Syllabus</a>"}]}"""
            else -> """{"exception": "moodle_exception", "errorcode": "unknown", "message": "Unexpected $function"}"""
        }
        respond(reply, HttpStatusCode.OK, json)
    }

    private val http = HttpClient(engine)
    private val scanner = ElmsScanner(MoodleClient(http), DriveClient(http))

    @Test
    fun scanFindsFilesDriveItemsAndPublicFolderContents() = runTest {
        val result = scanner.scan("token", nowSeconds = 1_700_000_000) { _, _ -> }

        assertEquals("Test Student", result.userName)
        assertEquals(listOf("Data Structures & Algorithms"), result.courses.map { it.name })
        assertTrue(result.warnings.isEmpty(), result.warnings.toString())

        val byTitle = result.items.associateBy { it.title }
        val lecture = byTitle.getValue("Lecture 1 (lecture1.pdf)")
        assertEquals(ItemKind.FILE, lecture.kind)
        assertEquals("Week 1", lecture.section)
        assertEquals(1_700_000_000, lecture.modified)
        assertEquals("https://elms.uiu.ac.bd/pluginfile.php/5/mod_resource/content/1/lecture1.pdf?forcedownload=1", lecture.url)

        assertTrue(result.items.none { it.fileName == "secret.pdf" }, "hidden modules are skipped")

        val slides = byTitle.getValue("Slides on Drive")
        assertEquals(ItemKind.DRIVE_FILE, slides.kind)
        assertEquals("pdf", slides.exportExtension)

        val sheet = result.items.first { it.fileName == "sheet.docx" }
        assertEquals(listOf("Lab sheets", "week1"), sheet.folderPath)

        val labFolder = byTitle.getValue("Lab files")
        assertEquals(ItemKind.DRIVE_FOLDER, labFolder.kind)
        val inFolder = byTitle.getValue("Lab 1.pdf")
        assertEquals(labFolder.key, inFolder.parentKey)
        assertEquals(listOf("Lab files"), inFolder.folderPath)

        val privateFolder = byTitle.getValue("Private notes")
        assertTrue(result.items.none { it.parentKey == privateFolder.key }, "private folders list nothing")

        val reading = result.items.first { "READINGDOC01" in it.key } // bare Google Doc link in a page
        assertEquals("Reading", reading.section)
        assertEquals("Google Doc", reading.title)
        assertEquals("Announcements", byTitle.getValue("Syllabus").section)
        assertEquals("Assignments", byTitle.getValue("Assignment 1 (a1.pdf)").section)

        assertTrue("mod_forum_get_forum_discussions" in calls)
        assertEquals(1, calls.count { it == "mod_forum_get_forum_discussions" }, "only the news forum is read")
    }

    @Test
    fun moodleErrorsBecomeExceptions() = runTest {
        val failing = HttpClient(MockEngine {
            respond("""{"exception": "x", "errorcode": "invalidtoken", "message": "Invalid token"}""", HttpStatusCode.OK, json)
        })
        val e = assertFailsWith<MoodleException> { MoodleClient(failing).siteInfo("bad") }
        assertEquals("invalidtoken", e.errorCode)
    }

    @Test
    fun loginReturnsTokenOrError() = runTest {
        val ok = HttpClient(MockEngine { respond("""{"token": "abc", "privatetoken": null}""", HttpStatusCode.OK, json) })
        assertEquals("abc", MoodleClient(ok).login("u", "p"))
        val bad = HttpClient(MockEngine { respond("""{"error": "Invalid login", "errorcode": "invalidlogin"}""", HttpStatusCode.OK, json) })
        assertEquals("invalidlogin", assertFailsWith<MoodleException> { MoodleClient(bad).login("u", "p") }.errorCode)
    }
}
