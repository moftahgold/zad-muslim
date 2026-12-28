package com.zadalmuslim.app.data

import android.content.Context
import android.net.Uri
import com.zadalmuslim.app.zad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/** One file with everything the user made, for a new phone. Added recordings are not in it. */
object Backup {
    private const val MARK = "zad-al-muslim"
    private const val LARGEST = 2_000_000

    suspend fun save(context: Context, target: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val text = JSONObject()
                .put("app", MARK)
                .put("version", 1)
                .put("settings", JSONObject(context.zad.settings.export()))
                .put("progress", JSONObject(context.zad.progress.export()))
                .toString()
            context.contentResolver.openOutputStream(target, "wt")?.use { it.write(text.toByteArray()) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    suspend fun load(context: Context, source: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val bytes = context.contentResolver.openInputStream(source)?.use { it.readBytesUpTo(LARGEST) } ?: return@withContext false
            val copy = JSONObject(String(bytes))
            if (copy.optString("app") != MARK) return@withContext false
            context.zad.progress.import(copy.getJSONObject("progress").toString()) &&
                context.zad.settings.import(copy.getJSONObject("settings"))
        } catch (_: IOException) {
            false
        } catch (_: JSONException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun java.io.InputStream.readBytesUpTo(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > limit) throw IOException("too large")
        }
    }
}
