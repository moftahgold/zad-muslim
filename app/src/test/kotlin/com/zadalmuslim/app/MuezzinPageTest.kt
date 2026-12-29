package com.zadalmuslim.app

import android.app.Application
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import com.sun.net.httpserver.HttpServer
import com.zadalmuslim.app.data.Muezzins
import com.zadalmuslim.app.data.PageFile
import com.zadalmuslim.app.ui.MuezzinClient
import com.zadalmuslim.app.ui.MuezzinPageState
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.Executors

/** From the button of the site to the recording in the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35])
class MuezzinPageTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val muezzin = Muezzins.load(app).groups.flatMap { it.muezzins }.first { it.id == "afasy" }
    private val threads = Executors.newCachedThreadPool()
    private var asked = ArrayList<String>()
    private var list = ""
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = threads
        createContext("/") { call ->
            val path = call.requestURI.path
            asked += "$path ${call.requestHeaders.getFirst("User-Agent")} ${call.requestHeaders.getFirst("Cookie")}"
            fun send(code: Int, type: String, bytes: ByteArray) {
                call.responseHeaders.add("Content-Type", type)
                call.sendResponseHeaders(code, bytes.size.toLong())
                call.responseBody.write(bytes)
            }
            call.use {
                when (path) {
                    "/audio/download/1" -> call.responseHeaders.add("Location", "/files/adhan.mp3").also { _ -> send(302, "text/html", ByteArray(3)) }
                    "/files/adhan.mp3" -> send(200, "audio/mpeg", ByteArray(100_000) { 7 })
                    "/audio/download/2" -> send(200, "text/html; charset=utf-8", "sign in".toByteArray())
                    "/audio/download/3" -> call.responseHeaders.add("Location", "/audio/download/3").also { _ -> send(301, "text/html", ByteArray(3)) }
                    "/list" -> send(200, "text/plain", list.toByteArray())
                    else -> send(404, "text/html", ByteArray(3))
                }
            }
        }
        start()
    }
    private val address = "http://127.0.0.1:${server.address.port}"

    @After
    fun close() {
        server.stop(0)
        threads.shutdownNow()
    }

    private fun file(path: String) = PageFile("$address$path", muezzin.page, "Browser/1") { "a=b" }

    private fun size(path: String, onPart: (Float) -> Unit = {}) = runBlocking { file(path).read({ app.assets.open("roots.pem") }, onPart) { it.readBytes().size } }

    @Test
    fun `a link of the site leads to the file through its redirects`() {
        var part = 0f
        assertEquals(100_000, size("/audio/download/1") { part = it })
        assertEquals(1f, part)
        assertEquals(listOf("/audio/download/1 Browser/1 a=b", "/files/adhan.mp3 Browser/1 a=b"), asked)
    }

    @Test
    fun `what is not a sound is refused`() {
        for (path in listOf("/audio/download/2", "/audio/download/3", "/nothing")) assertThrows(path, IOException::class.java) { size(path) }
        assertTrue(asked.size < 10)
    }

    @Suppress("DEPRECATION")
    @Test
    fun `only the file comes into the app`() {
        val state = MuezzinPageState(muezzin)
        val client = MuezzinClient(state)
        val web = WebView(app)
        fun press(address: String) = if (android.os.Build.VERSION.SDK_INT == 24) client.shouldOverrideUrlLoading(web, address) else client.shouldOverrideUrlLoading(web, Request(address))
        assertTrue(!press("https://audio.islamweb.net/audio/index.php"))
        assertTrue(!press("https://www.islamweb.net/ar/"))
        assertNull(state.file)
        assertNull(shadowOf(app).nextStartedActivity)
        // Another site opens in the browser, and what is no page at all goes nowhere.
        assertTrue(press("https://example.com/audio/download/9"))
        assertEquals("https://example.com/audio/download/9", shadowOf(app).nextStartedActivity.dataString)
        for (bad in listOf("intent://x#Intent;end", "file:///data/data/x", "market://details?id=x")) assertTrue(bad, press(bad))
        assertNull(shadowOf(app).nextStartedActivity)
        assertNull(state.file)
        assertTrue(press("https://audio.islamweb.net/audio/download/206930"))
        assertEquals("https://audio.islamweb.net/audio/download/206930", state.file!!.address)
    }

    @Test
    fun `the file of another page is not kept under this name`() {
        val state = MuezzinPageState(muezzin)
        val web = WebView(app)
        shadowOf(web).pushEntryToHistory(muezzin.page)
        shadowOf(web).pushEntryToHistory("https://audio.islamweb.net/audio/info/122646")
        state.take(web, "https://audio.islamweb.net/audio/download/122646")
        assertNull(state.file)
        assertTrue(muezzin.name in state.problem)
        web.goBack()
        state.take(web, "https://audio.islamweb.net/audio/download/206930")
        assertEquals("", state.problem)
        assertTrue(state.file != null)
    }

    private class Request(private val address: String) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(address)
        override fun isForMainFrame() = true
        override fun isRedirect() = false
        override fun hasGesture() = true
        override fun getMethod() = "GET"
        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    @Test
    fun `a newer list takes the place of the one in the app, and a broken one does not`() = runBlocking {
        val own = Muezzins.load(app)
        val text = app.assets.open("muezzins.json").use { it.readBytes().decodeToString() }
        val prefs = app.getSharedPreferences("muezzins", 0)
        suspend fun refresh(new: String) = prefs.edit().clear().commit().let { _ ->
            list = new
            Muezzins.refresh(app, "$address/list")
        }
        assertNull(refresh(text))
        assertNull(refresh("<html>"))
        val newer = text.replace("\"v\": ${own.version}", "\"v\": 99")
        assertNull(refresh(newer.replaceFirst("\"p\"", "\"q\"")))
        // What the screen could not show, or would show empty.
        assertNull(refresh(newer.replace("المسجد الحرام\", \"i\"", "الخليج\", \"i\"")))
        assertNull(refresh(newer.replace("\"fidah\"", "\"mulla\"")))
        assertNull(refresh(newer.replaceFirst("https://audio.islamweb.net", "https:")))
        assertNull(refresh("""{"v": 99, "site": "", "button": "", "note": "", "groups": []}"""))
        assertNull(refresh(newer + " ".repeat(300_000)))
        assertEquals(own.version, Muezzins.load(app).version)
        val moved = newer.replace("audio.islamweb.net", "new.example.org")
        assertEquals(99, refresh(moved)!!.version)
        assertTrue(Muezzins.load(app).groups.flatMap { it.muezzins }.all { "new.example.org" in it.page })
        // Once a day is enough.
        val before = asked.size
        assertNull(Muezzins.refresh(app, "$address/list"))
        assertEquals(before, asked.size)
    }
}
