package com.example.texteditor.data

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EditorRepositoryTest {

    /** Menguji jalur nyata DataStore + berkas draf, yang tidak bisa dijalankan di JVM. */
    @Test
    fun sesiTersimpanDanDipulihkan() = runTest {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val repo = EditorRepository(context)
        val id = "uji-${System.currentTimeMillis()}"

        try {
            repo.saveSession(
                listOf(
                    TabSnapshot(
                        id = id,
                        untitledNo = 6,
                        text = "isi draf $id",
                        uri = null,
                        name = "catatan.md",
                        dirty = true,
                        crlf = false,
                        selStart = 2,
                        selEnd = 5,
                        scroll = 17,
                        language = "markdown",
                        langManual = true,
                        viewMode = "split",
                        previewScroll = 31,
                    )
                ),
                id,
            )

            val session = repo.loadSession()!!
            val tab = session.tabs.single { it.id == id }

            assertEquals(id, session.activeId)
            assertEquals(6, tab.untitledNo)
            assertEquals("isi draf $id", tab.text)
            assertEquals("catatan.md", tab.name)
            assertEquals(2, tab.selStart)
            assertEquals(5, tab.selEnd)
            assertEquals(17, tab.scroll)
            assertEquals("markdown", tab.language)
            assertEquals("split", tab.viewMode)
            assertEquals(31, tab.previewScroll)
            assertTrue(tab.dirty)
        } finally {
            File(context.filesDir, "draft_$id.txt").delete()
        }
    }
}
