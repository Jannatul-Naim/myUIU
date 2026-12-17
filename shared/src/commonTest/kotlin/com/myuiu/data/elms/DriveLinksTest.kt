package com.myuiu.data.elms

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DriveLinksTest {
    private val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz_-123"

    @Test
    fun parsesEveryDriveUrlShape() {
        val cases = mapOf(
            "https://drive.google.com/file/d/$id/view?usp=sharing" to DriveRef.Type.FILE,
            "https://drive.google.com/file/u/1/d/$id/view" to DriveRef.Type.FILE,
            "https://drive.google.com/open?id=$id" to DriveRef.Type.FILE,
            "https://drive.google.com/uc?export=download&id=$id" to DriveRef.Type.FILE,
            "https://drive.google.com/uc?export=download&amp;id=$id" to DriveRef.Type.FILE,
            "https://drive.google.com/drive/folders/$id?usp=sharing" to DriveRef.Type.FOLDER,
            "https://drive.google.com/drive/u/0/folders/$id" to DriveRef.Type.FOLDER,
            "https://docs.google.com/document/d/$id/edit" to DriveRef.Type.DOCUMENT,
            "https://docs.google.com/presentation/d/$id/edit#slide=id.p" to DriveRef.Type.PRESENTATION,
            "https://docs.google.com/spreadsheets/u/0/d/$id/edit" to DriveRef.Type.SPREADSHEET,
        )
        for ((url, type) in cases) {
            assertEquals(DriveRef(id, type), DriveLinks.parse(url), url)
        }
    }

    @Test
    fun ignoresOtherLinks() {
        assertNull(DriveLinks.parse("https://elms.uiu.ac.bd/mod/resource/view.php?id=55"))
        assertNull(DriveLinks.parse("https://www.youtube.com/watch?v=abc"))
    }

    @Test
    fun findsAnchorsWithLabelsAndBareUrls() {
        val html = """
            <p>Slides: <a href="https://drive.google.com/file/d/$id/view?usp=sharing&amp;x=1">Week 1 slides</a></p>
            <p>Folder https://drive.google.com/drive/folders/FOLDER_ID_123456.</p>
            <p><a href="https://www.youtube.com/watch?v=abc">Recording</a></p>
        """.trimIndent()
        val links = DriveLinks.findLinks(html)
        assertEquals(3, links.size)
        assertEquals("https://drive.google.com/file/d/$id/view?usp=sharing&x=1", links[0].url)
        assertEquals("Week 1 slides", links[0].label)

        val refs = DriveLinks.findDriveRefs(html)
        assertEquals(listOf(id, "FOLDER_ID_123456"), refs.map { it.first.id })
        assertEquals(DriveRef.Type.FOLDER, refs[1].first.type)
        assertEquals("Week 1 slides", refs[0].second)
    }

    @Test
    fun downloadAndExportUrls() {
        assertEquals(
            "https://drive.usercontent.google.com/download?id=$id&export=download&confirm=t",
            DriveRef(id, DriveRef.Type.FILE).downloadUrl,
        )
        assertEquals("pdf", DriveRef(id, DriveRef.Type.PRESENTATION).exportExtension)
        assertEquals("xlsx", DriveRef(id, DriveRef.Type.SPREADSHEET).exportExtension)
        assertNull(DriveRef(id, DriveRef.Type.FOLDER).downloadUrl)
    }

    @Test
    fun readsPublicFolderViewAndRejectsSignInPage() {
        val html = """
            <div class="flip-entries">
              <div class="flip-entry" id="entry-FILEID_aaaaaaaa" tabindex="0">
                <a href="https://drive.google.com/file/d/FILEID_aaaaaaaa/view?usp=drive_web" target="_blank">
                  <div class="flip-entry-title">Lecture 1 &amp; 2.pdf</div></a>
              </div>
              <div class="flip-entry" id="entry-SUBFOLDER_bbbbbb" tabindex="0">
                <a href="https://drive.google.com/drive/folders/SUBFOLDER_bbbbbb" target="_blank">
                  <div class="flip-entry-title">Lab</div></a>
              </div>
            </div>
        """.trimIndent()
        val entries = DriveClient.parseFolderView(html)!!
        assertEquals(listOf("Lecture 1 & 2.pdf", "Lab"), entries.map { it.name })
        assertEquals(DriveRef("FILEID_aaaaaaaa", DriveRef.Type.FILE), entries[0].ref)
        assertEquals(DriveRef.Type.FOLDER, entries[1].ref.type)

        assertNull(DriveClient.parseFolderView("<html><title>Sign in - Google Accounts</title></html>"))
    }

    @Test
    fun htmlHelpers() {
        assertEquals("A & B ' é", Html.text("<b>A</b> &amp; B &#39; &#xe9;"))
    }
}
