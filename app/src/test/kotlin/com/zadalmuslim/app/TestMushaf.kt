package com.zadalmuslim.app

import android.content.Context
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.Surahs
import java.io.DataInputStream
import java.io.File
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/** The files that are at the source, on a phone that has all of them or on a server of the test itself. */
object TestMushaf {
    private val source = File("../mushaf")

    class Notes(override var wanted: Set<Int> = emptySet()) : MushafPages.Memory {
        var asked = 0
        override var mayCost = false

        /** Whether the phone is on its own data. */
        @Volatile
        var isCostly = false

        override fun mustWait() = isCostly && !mayCost

        override fun goOnLater() {
            asked++
        }
    }

    private fun name(qalun: Boolean) = if (qalun) "qalun" else "hafs"

    fun pages(context: Context, qalun: Boolean, folder: File, sources: List<String>, notes: Notes = Notes()) =
        MushafPages(name(qalun), folder, context.assets::open, sources, notes, pause = 50)

    /** All pages of a riwayah, unpacked once for all tests. */
    @Synchronized
    fun whole(context: Context, qalun: Boolean): MushafPages {
        val name = name(qalun)
        val table = context.assets.open("mushaf/$name.bin").use { ByteBuffer.wrap(it.readBytes()).order(ByteOrder.LITTLE_ENDIAN) }
        val mark = table.array().contentHashCode()
        val folder = File("build/mushaf-$mark/$name")
        if (folder.list()?.size != Surahs.PAGES) {
            folder.mkdirs()
            for (juz in 1..30) DataInputStream(File(source, "$name/${"%02d".format(juz)}.zad").inputStream().buffered()).use { file ->
                for (page in MushafPages.pagesOf(juz)) File(folder, "$page.zad").writeBytes(ByteArray(table.getInt(3 + (page - 1) * 8)).also(file::readFully))
            }
        }
        return pages(context, qalun, folder, emptyList())
    }

    fun install(context: Context) {
        for (qalun in listOf(false, true)) MushafPages.use(qalun, whole(context, qalun))
        MushafPages.setAsked(context)
    }

    /** A phone that has only the pages of the app itself. */
    fun empty(context: Context, address: String, wanted: Set<Int> = emptySet()) {
        for (qalun in listOf(false, true)) {
            MushafPages.use(qalun, pages(context, qalun, newFolder(), listOf(address), Notes(wanted)))
        }
        context.getSharedPreferences("mushaf", Context.MODE_PRIVATE).edit().clear().commit()
    }

    fun newFolder() = File("build/phones/${System.nanoTime()}")

    /**
     * How the source answers can be changed at any time: "good", "whole" (knows no ranges), "half" (breaks off
     * halfway), "damaged", "lost" (404), "login" (the page of a hotel), "shifted" (other bytes), "zipped",
     * "none" (416), "slow" (never ends) or "off" (nobody there).
     */
    class Server(@Volatile var answer: String) : AutoCloseable {
        val asked = CopyOnWriteArrayList<String>()
        private val threads = Executors.newCachedThreadPool()
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = threads
            createContext("/") { it.use(::answer) }
            start()
        }
        val address = "http://127.0.0.1:${server.address.port}"

        private fun answer(call: HttpExchange) {
            val range = call.requestHeaders.getFirst("Range").orEmpty()
            asked += "${call.requestURI.path} $range"
            val file = File(source, call.requestURI.path).readBytes()
            val (first, last) = range.removePrefix("bytes=").split('-').map { it.toInt() }
            val part = file.copyOfRange(first, last + 1)
            when (answer) {
                "good" -> send(call, 206, part, first, file.size)
                "whole" -> send(call, 200, file)
                // A single page is short enough to come through.
                "half" -> send(call, 206, part, first, file.size, if (part.size > 150_000) part.size / 2 else part.size)
                "damaged" -> send(call, 206, part.also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }, first, file.size)
                "lost" -> send(call, 404, "Not found".toByteArray())
                "shifted" -> send(call, 206, part, 0, file.size)
                "zipped" -> {
                    call.responseHeaders.add("Content-Encoding", "gzip")
                    call.sendResponseHeaders(200, 0)
                    java.util.zip.GZIPOutputStream(call.responseBody).use { it.write(file) }
                }
                "none" -> send(call, 416, ByteArray(1))
                "login" -> send(call, 200, "<html>Welcome</html>".toByteArray())
                "slow" -> {
                    call.responseHeaders.add("Content-Range", "bytes $first-$last/${file.size}")
                    call.sendResponseHeaders(206, part.size.toLong())
                    call.responseBody.write(part, 0, 100)
                    call.responseBody.flush()
                    Thread.sleep(60_000)
                }
                else -> Unit
            }
        }

        private fun send(call: HttpExchange, code: Int, bytes: ByteArray, first: Int = -1, of: Int = 0, only: Int = bytes.size) {
            if (first >= 0) call.responseHeaders.add("Content-Range", "bytes $first-${first + bytes.size - 1}/$of")
            call.sendResponseHeaders(code, bytes.size.toLong())
            call.responseBody.write(bytes, 0, only)
            call.responseBody.flush()
        }

        override fun close() {
            server.stop(0)
            threads.shutdownNow()
        }
    }

    fun server(answer: String) = Server(answer)
}
