package com.myuiu.data.elms

import com.myuiu.domain.elms.ElmsItem
import com.myuiu.domain.elms.ItemKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FileNamesTest {
    @Test
    fun safeNamesWorkOnWindowsAndAndroid() {
        assertEquals("CSE 2215_ Data_Structures", ElmsRepository.safeName("CSE 2215: Data/Structures"))
        assertEquals("_CON", ElmsRepository.safeName("CON"))
        assertEquals("_nul.txt", ElmsRepository.safeName("nul.txt"))
        assertEquals("notes", ElmsRepository.safeName("notes. "))
        assertEquals("file", ElmsRepository.safeName("???".replace("?", "")))
        val long = ElmsRepository.safeName("x".repeat(300) + ".pdf")
        assertTrue(long.length <= 120 && long.endsWith(".pdf"))
    }

    private val item = ElmsItem("k", 1, "s", "Week 1 slides", ItemKind.DRIVE_FILE, "u", fileName = null)

    @Test
    fun fileNameFromHeadersOrTitle() {
        assertEquals("Lecture 1.pdf", ElmsRepository.fileNameFor(item, "attachment; filename=\"Lecture 1.pdf\""))
        assertEquals("Lecture ১.pdf", ElmsRepository.fileNameFor(item, "attachment; filename*=UTF-8''Lecture%20%E0%A7%A7.pdf"))
        assertEquals("Week 1 slides", ElmsRepository.fileNameFor(item, null))
        assertEquals("Week 1 slides.pdf", ElmsRepository.fileNameFor(item.copy(exportExtension = "pdf"), null))
        assertEquals(
            "Deck.pdf",
            ElmsRepository.fileNameFor(item.copy(exportExtension = "pdf"), "attachment; filename=\"Deck.pdf\""),
        )
    }
}
