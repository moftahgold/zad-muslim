package com.zadalmuslim.app.data

import com.zadalmuslim.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * The file behind a link that the user pressed on a web page, fetched the way the browser itself does it:
 * with the name and the cookies it has there, and through every redirect.
 */
class PageFile(val address: String, private val page: String, private val agent: String, private val cookies: (String) -> String?) {
    /** [onPart] hears how much is there, from 0 to 1, when the site tells the size. */
    suspend fun <T> read(roots: () -> InputStream, onPart: (Float) -> Unit, take: (InputStream) -> T): T = withContext(Dispatchers.IO) {
        var at = safe(address)
        repeat(MOST) {
            val connection = Web.open(at, roots)
            var result: Result<T>? = null
            Web.using(connection) {
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", agent)
                connection.setRequestProperty("Referer", page)
                cookies(at)?.let { connection.setRequestProperty("Cookie", it) }
                when (connection.responseCode) {
                    200 -> {
                        // An answer in words is not the adhan, but why there is none.
                        if (connection.contentType.orEmpty().startsWith("text/")) throw IOException("a page")
                        result = Result.success(connection.inputStream.use { take(Counted(it, connection.contentLength, onPart)) })
                    }
                    301, 302, 303, 307, 308 -> at = safe(URL(URL(at), connection.getHeaderField("Location") ?: throw IOException("nowhere")).toString())
                    else -> throw IOException("${connection.responseCode}")
                }
            }
            result?.let { return@withContext it.getOrThrow() }
        }
        throw IOException("round and round")
    }

    private class Counted(from: InputStream, private val size: Int, private val onPart: (Float) -> Unit) : FilterInputStream(from) {
        private var there = 0L

        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also {
            if (it > 0 && size > 0) {
                there += it
                onPart((there.toFloat() / size).coerceAtMost(1f))
            }
        }
    }

    companion object {
        private const val MOST = 6
        private val SOUNDS = listOf(".mp3", ".m4a", ".ogg", ".oga", ".opus", ".aac", ".wav")

        /** Android refuses connections that anybody on the way can read, and sites have the same file under both. */
        private fun safe(address: String) = if (address.startsWith("http://") && !BuildConfig.DEBUG) "https" + address.drop(4) else address

        /** Whether a link leads to a file and not to one more page. */
        fun isFile(address: String): Boolean {
            val path = address.substringBefore('#').substringBefore('?').lowercase(Locale.ROOT)
            return "/download/" in path || SOUNDS.any(path::endsWith)
        }

        /** Whether both are of the same site, as audio.example.net and www.example.net are. */
        fun isSameSite(a: String?, b: String?): Boolean = a != null && b != null && (a == b || site(a) == site(b))

        private fun site(host: String) = host.lowercase(Locale.ROOT).split('.').takeLast(2)
    }
}
