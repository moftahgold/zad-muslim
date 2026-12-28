package com.zadalmuslim.app

import android.app.Application
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.MushafFile
import com.zadalmuslim.app.data.MushafLook
import com.zadalmuslim.app.data.MushafPainter
import com.zadalmuslim.app.data.Surahs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MushafTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun everyVerseOfBothRiwayahsIsThereOnceAndInOrder() {
        for (qalun in listOf(false, true)) {
            val file = MushafFile.open(app, qalun)
            assertEquals(604, file.pages)
            val seen = ArrayList<Pair<Int, Int>>()
            val titles = ArrayList<Int>()
            for (n in 1..604) {
                val page = file.page(n)
                titles += page.titles.map { it.surah }
                // A verse can go on from one page to the next.
                for (a in page.ayahs) if (seen.lastOrNull() != a.surah to a.ayah) seen += a.surah to a.ayah
                assertTrue("page $n", page.text.isNotEmpty() && page.ayahs.all { a -> a.boxes.all { it.right <= 346 && it.bottom <= 551 } })
                for (title in page.titles) assertEquals("title $title on $n", n, Surahs.firstPage[title.surah - 1])
            }
            assertEquals((1..114).toList(), titles)
            assertEquals((1..114).flatMap { s -> (1..Surahs.verses(s, qalun)).map { s to it } }, seen)
        }
    }

    @Test
    fun picturesForTheEye() {
        val pages = (System.getProperty("pages") ?: "1,2,3,50,293,562,604").split(',').map { it.trim().toInt() }
        for (qalun in listOf(false, true)) {
            for (n in pages) {
                val style = if (n % 3 == 0) MushafLook.AYAHS else if (n % 3 == 1) MushafLook.PLAIN else MushafLook.LINES
                val start = System.nanoTime()
                val page = MushafFile.open(app, qalun).page(n)
                val read = System.nanoTime()
                val picture = MushafPainter.draw(page, MushafLook(style, n % 4), 1080, 1722, 1080 / 345f)
                println("page $n read ${(read - start) / 1_000_000} ms, drawn ${(System.nanoTime() - read) / 1_000_000} ms")
                val out = File("build/screens/mushaf-${if (qalun) "q" else "h"}-$n.png").apply { parentFile?.mkdirs() }
                FileOutputStream(out).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
