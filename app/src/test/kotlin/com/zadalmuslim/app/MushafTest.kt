package com.zadalmuslim.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.MushafFile
import com.zadalmuslim.app.data.MushafLook
import com.zadalmuslim.app.data.MushafPainter
import com.zadalmuslim.app.data.QuranText
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.data.Tajweed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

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
                for (title in page.titles) {
                    assertEquals("title ${title.surah} on $n", n, Surahs.firstPage[title.surah - 1])
                    // The band of a name never lies on a line of verses.
                    val middle = (title.top + title.bottom) / 2
                    assertTrue("title ${title.surah} on $n", page.ayahs.all { a -> a.boxes.none { middle in it.top..it.bottom } })
                }
            }
            assertEquals((1..114).toList(), titles)
            assertEquals((1..114).flatMap { s -> (1..Surahs.verses(s, qalun)).map { s to it } }, seen)
        }
    }

    /** The text that is searched has the verses of the pages, each where it begins, and leads to the right words. */
    @Test
    fun theTextFindsEveryVerseOnItsPage() {
        for (qalun in listOf(false, true)) {
            val file = MushafFile.open(app, qalun)
            val first = HashMap<Pair<Int, Int>, Int>()
            for (n in 1..604) for (a in file.page(n).ayahs) first.getOrPut(a.surah to a.ayah) { n }
            val text = QuranText.open(app, qalun)
            assertEquals(first.size, text.verses.size)
            val off = text.verses.filter { first[it.surah to it.ayah] != it.page }
            assertEquals(off.joinToString { "${it.surah}:${it.ayah} ${it.page} ${first[it.surah to it.ayah]}" }, 0, off.size)

            fun words(term: String) = text.find(term).map { f -> f.excerpt().let { (whole, lit) -> whole.substring(lit.first, lit.last) } }
            assertEquals(89, text.find("يا أيها الذين آمنوا").size)
            assertEquals(text.find("يا أيها الذين آمنوا").size, text.find("ياأَيُّهَا الّذين ءامنوا").size)
            assertTrue(words("أولم يروا").all { it.split(' ').size == 2 } && words("أولم يروا").size == words("أو لم يروا").size)
            assertEquals(2, text.find("إن مع العسر يسرا").size)
            assertEquals(emptyList<Any>(), text.find("في"))
            for (found in text.find("الصلاة")) assertTrue(found.words.last - found.words.first == 0)
            assertEquals(1, text.find("وجعلنا من الماء كل شيء حي").size)
        }
        val hafs = QuranText.open(app, false)
        assertEquals("ٱلۡفُسُوقُ", hafs.find("الاسم الفسوق").single().let { it.verse.text.split(' ')[it.words.last] })
        assertEquals(listOf(2 to 255, 3 to 2, 20 to 111), listOf("الحي القيوم", "للحي القيوم").flatMap { hafs.find(it) }.map { it.verse.surah to it.verse.ayah })
    }

    /** The coloured pages hold the same letters as the plain ones: only the colours and the cuts differ. */
    @Test
    fun theColoursOfTajweedAddAndLoseNoInk() {
        val file = MushafFile.open(app, false)
        val found = IntArray(Tajweed.rules.size)
        for (n in 1..604) {
            val plain = file.page(n)
            val page = file.page(n, tajweed = true)
            assertTrue("page $n", plain.rules.isEmpty() && page.rules.isNotEmpty())
            assertEquals(plain.names.size, page.names.size)
            for ((rule, _) in page.rules) found[rule]++
            if (n % 20 != 3) continue
            val ink = listOf(plain, page).map { p ->
                val bitmap = Bitmap.createBitmap(690, 1100, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.scale(2f, 2f)
                for (path in p.text + p.marks + p.names + p.rules.map { it.second }) canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG))
                IntArray(690 * 1100).also { bitmap.getPixels(it, 0, 690, 0, 0, 690, 1100) }.map { it ushr 24 }
            }
            val off = ink[0].zip(ink[1]).count { (a, b) -> abs(a - b) > 96 }
            assertTrue("page $n: $off", off < 40)
        }
        assertTrue(found.toList().toString(), found.all { it > 150 })
    }

    @Test
    fun picturesForTheEye() {
        val pages = (System.getProperty("pages") ?: "1,2,3,50,293,562,604").split(',').map { it.trim().toInt() }
        for (qalun in listOf(false, true)) {
            for (n in pages) {
                val style = System.getProperty("style")?.toInt() ?: if (n % 3 == 0) MushafLook.AYAHS else if (n % 3 == 1) MushafLook.PLAIN else MushafLook.LINES
                val start = System.nanoTime()
                val page = MushafFile.open(app, qalun).page(n, !qalun && style == MushafLook.TAJWEED)
                val read = System.nanoTime()
                val picture = MushafPainter.draw(page, MushafLook(style, n % 4), 1080, 1722, 1080 / 345f)
                println("page $n read ${(read - start) / 1_000_000} ms, drawn ${(System.nanoTime() - read) / 1_000_000} ms")
                val out = File("build/screens/mushaf-${if (qalun) "q" else "h"}-$n.png").apply { parentFile?.mkdirs() }
                FileOutputStream(out).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
