package com.myuiu.data.elms

import com.myuiu.domain.elms.DownloadState
import com.myuiu.domain.elms.ElmsCourse
import com.myuiu.domain.elms.ElmsItem
import com.myuiu.domain.elms.ElmsLibrary
import com.myuiu.domain.elms.ItemKind
import com.myuiu.platform.SavedFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LibraryMergerTest {
    private val course = ElmsCourse(1, "Data Structures", "CSE 2215")

    private fun item(key: String, modified: Long = 100) =
        ElmsItem(key = key, courseId = 1, section = "Week 1", title = key, kind = ItemKind.FILE, url = "u", modified = modified)

    private fun scan(vararg items: ElmsItem) = ScanResult("Student", listOf(course), items.toList(), emptyList())

    @Test
    fun firstScanMarksNothingNew() {
        val (lib, summary) = LibraryMerger.merge(ElmsLibrary(), scan(item("a"), item("b")), nowMillis = 10)
        assertEquals(0, summary.newItems)
        assertTrue(lib.items.none { it.isNew })
        assertEquals(10, lib.lastScan)
    }

    @Test
    fun laterScanMarksOnlyAddedItemsNew() {
        val (first, _) = LibraryMerger.merge(ElmsLibrary(), scan(item("a")), nowMillis = 10)
        val (second, summary) = LibraryMerger.merge(first, scan(item("a"), item("b")), nowMillis = 20)
        assertEquals(1, summary.newItems)
        assertFalse(second.items.first { it.key == "a" }.isNew)
        assertTrue(second.items.first { it.key == "b" }.isNew)
        assertEquals(1, second.newCount())
    }

    @Test
    fun keepsLocalStateAndFlagsChangedFiles() {
        val saved = SavedFile("/x/a.pdf", "Downloads/myUIU/a.pdf")
        val old = ElmsLibrary(
            lastScan = 10,
            items = listOf(
                item("a").copy(download = DownloadState.DOWNLOADED, saved = saved, firstSeen = 5),
                item("b").copy(download = DownloadState.DOWNLOADED, saved = saved, firstSeen = 5),
            ),
        )
        val (lib, summary) = LibraryMerger.merge(old, scan(item("a"), item("b", modified = 200)), nowMillis = 20)
        val a = lib.items.first { it.key == "a" }
        val b = lib.items.first { it.key == "b" }
        assertEquals(DownloadState.DOWNLOADED, a.download)
        assertEquals(5, a.firstSeen)
        assertFalse(a.isNew)

        assertEquals(1, summary.updatedItems)
        assertTrue(b.isNew && b.updated)
        assertEquals(DownloadState.NONE, b.download)
        assertEquals(saved, b.saved) // old copy kept until the new one replaces it
    }

    @Test
    fun removedItemsDisappear() {
        val old = ElmsLibrary(lastScan = 10, items = listOf(item("a"), item("gone")))
        val (lib, _) = LibraryMerger.merge(old, scan(item("a")), nowMillis = 20)
        assertEquals(listOf("a"), lib.items.map { it.key })
    }
}
