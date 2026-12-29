package com.zadalmuslim.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.data.Trouble
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.system.measureTimeMillis

/** The way of the pages to the phone, on good connections and on all kinds of bad ones. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MushafPagesTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val folder = TestMushaf.newFolder()
    private val notes = TestMushaf.Notes()

    private fun phone(vararg sources: TestMushaf.Server) = TestMushaf.pages(app, false, folder, sources.map { it.address }, notes)

    private fun MushafPages.finish() = runBlocking { withTimeout(20_000) { goOn()?.join() } }

    private fun with(answer: String, test: suspend CoroutineScope.(TestMushaf.Server) -> Unit) = TestMushaf.server(answer).use { runBlocking { test(it) } }

    @Test
    fun `the first pages need no connection`() = with("off") { server ->
        val pages = phone(server)
        for (n in 1..MushafPages.INSIDE) assertNotNull(pages.page(n, tajweed = true))
        assertNull(pages.page(4))
        assertEquals(3, pages.shelf.value.count)
        assertTrue(server.asked.isEmpty())
    }

    @Test
    fun `a page comes alone and stays`() = with("good") { server ->
        val pages = phone(server)
        assertNull(pages.bring(300))
        assertEquals(1, server.asked.size)
        assertTrue(server.asked[0], server.asked[0].startsWith("/hafs/15.zad bytes=") && !server.asked[0].contains("bytes=0-"))
        assertEquals(300, pages.page(300)!!.number)
        assertEquals(TestMushaf.whole(app, false).page(300)!!.ayahs.map { it.surah to it.ayah }, pages.page(300)!!.ayahs.map { it.surah to it.ayah })
        server.answer = "off"
        // The app was closed since.
        assertNull(phone(server).bring(300))
        assertNotNull(phone(server).page(300))
        assertEquals(1, server.asked.size)
    }

    @Test
    fun `a juz comes in one piece and leaves out what is there`() = with("good") { server ->
        val pages = phone(server)
        pages.bring(590)
        pages.want(listOf(30))
        pages.finish()
        assertEquals(23, pages.shelf.value.countOf(MushafPages.pagesOf(30)))
        assertEquals("the page, and the parts before and after it", 3, server.asked.size)
        assertEquals(emptySet<Int>(), pages.shelf.value.wanted)
        assertEquals(emptySet<Int>(), notes.wanted)
        assertTrue(notes.asked > 0)
    }

    @Test
    fun `the whole mushaf comes`() = with("good") { server ->
        val pages = phone(server)
        pages.want(1..30)
        pages.finish()
        assertTrue(pages.shelf.value.isWhole)
        assertNull(pages.shelf.value.trouble)
        for (n in 1..Surahs.PAGES step 7) assertNotNull(pages.page(n, tajweed = true))
        assertTrue(phone(server).shelf.value.isWhole)
    }

    @Test
    fun `a connection that breaks again and again still brings all`() = with("half") { server ->
        val pages = phone(server)
        pages.want(listOf(12, 13))
        // Each time some pages come before it breaks, and it goes on by itself.
        pages.finish()
        assertNull(pages.shelf.value.trouble)
        assertTrue("${server.asked.size}", server.asked.size in 6..20)
        assertEquals(40, pages.shelf.value.countOf(MushafPages.pagesOf(12).first..MushafPages.pagesOf(13).last))
        for (n in MushafPages.pagesOf(12)) assertNotNull(pages.page(n))
    }

    @Test
    fun `a source that knows no ranges is good too`() = with("whole") { server ->
        val pages = phone(server)
        assertNull(pages.bring(45))
        // What came before it in the same file is not thrown away.
        assertEquals(4, pages.shelf.value.countOf(42..61))
        assertNotNull(pages.page(45))
    }

    @Test
    fun `nothing broken is kept`() {
        for (answer in listOf("damaged", "login", "lost")) with(answer) { server ->
            val pages = phone(server)
            assertEquals(answer, Trouble.UNREACHABLE, pages.bring(100))
            assertEquals(3, pages.shelf.value.count)
            assertTrue(folder.list().isNullOrEmpty())
        }
    }

    @Test
    fun `the second source helps out and is asked first from then on`() = with("lost") { bad ->
        TestMushaf.server("good").use { good ->
            val pages = phone(bad, good)
            assertNull(pages.bring(100))
            assertNull(pages.bring(200))
            assertEquals(1, bad.asked.size)
            assertEquals(2, good.asked.size)
        }
    }

    @Test
    fun `without a connection it says so at once and waits`() {
        val server = TestMushaf.server("good").apply { close() }
        val pages = phone(server)
        runBlocking { assertEquals(Trouble.OFFLINE, pages.bring(100)) }
        pages.want(listOf(5))
        pages.finish()
        assertEquals(Trouble.OFFLINE, pages.shelf.value.trouble)
        assertEquals(setOf(5), notes.wanted)
    }

    @Test
    fun `it goes on after the app was closed`() = with("off") { server ->
        phone(server).apply { want(listOf(2)) }.finish()
        server.answer = "good"
        val again = phone(server)
        assertEquals(setOf(2), again.shelf.value.wanted)
        again.finish()
        assertEquals(20, again.shelf.value.countOf(MushafPages.pagesOf(2)))
        assertNull(again.goOn())
    }

    @Test
    fun `a page that nobody waits for any more is given up`() = with("slow") { server ->
        val pages = phone(server)
        val reader = launch(Dispatchers.Default) { pages.bring(100) }
        while (server.asked.isEmpty()) delay(20)
        delay(200)
        assertTrue(measureTimeMillis { reader.cancel(); reader.join() } < 2_000)
    }

    @Test
    fun `it stops when it is told to and gives the room back`() = with("good") { server ->
        val pages = phone(server)
        pages.want(1..30)
        withTimeout(10_000) { while (pages.shelf.value.count < 30) delay(5) }
        pages.forget(1..30)
        withTimeout(10_000) { while (pages.goOn() != null) delay(5) }
        delay(500)
        val there = pages.shelf.value.count
        delay(300)
        assertEquals(there, pages.shelf.value.count)
        assertTrue(there < Surahs.PAGES)
        pages.clear()
        withTimeout(10_000) { while (pages.shelf.value.count > MushafPages.INSIDE) delay(5) }
        assertTrue(folder.list().isNullOrEmpty())
    }

    @Test
    fun `a page that got damaged on the phone comes again`() = with("good") { server ->
        val pages = phone(server)
        pages.bring(77)
        File(folder, "77.zad").writeBytes(ByteArray(500))
        assertNull(pages.page(77))
        assertTrue(!pages.shelf.value.has(77))
        assertNull(pages.bring(77))
        assertNotNull(pages.page(77))
    }

    @Test
    fun `a full phone is told apart from a bad connection`() = with("good") { server ->
        // Nothing can be written where a file stands in the place of the folder.
        folder.parentFile!!.mkdirs()
        folder.writeText("")
        val pages = phone(server)
        assertEquals(Trouble.FULL, pages.bring(100))
        pages.want(listOf(3))
        pages.finish()
        assertEquals(Trouble.FULL, pages.shelf.value.trouble)
    }
}
