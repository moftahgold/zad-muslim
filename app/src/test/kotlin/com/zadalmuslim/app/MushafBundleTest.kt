package com.zadalmuslim.app

import com.zadalmuslim.app.data.MushafBundle
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.Surahs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.InflaterInputStream

/** The pages inside the app are the very pages of the source, for both riwayat. */
class MushafBundleTest {
    @Test
    fun hafs() = same("hafs")

    @Test
    fun qalun() = same("qalun")

    private fun same(name: String) {
        val bundle = MushafBundle { File("src/main/assets/mushaf/$name.pack").inputStream() }
        assertEquals(Surahs.PAGES, bundle.pages)
        val table = ByteBuffer.wrap(File("src/main/assets/mushaf/$name.bin").readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        for (juz in 1..30) {
            DataInputStream(File("../mushaf/$name/${"%02d".format(juz)}.zad").inputStream().buffered()).use { file ->
                for (page in MushafPages.pagesOf(juz)) {
                    val zipped = ByteArray(table.getInt(3 + (page - 1) * 8)).also(file::readFully)
                    val raw = ByteArrayOutputStream().also { out -> InflaterInputStream(zipped.inputStream()).use { it.copyTo(out) } }.toByteArray()
                    assertArrayEquals("$name page $page", raw, bundle.page(page))
                }
            }
        }
    }
}
