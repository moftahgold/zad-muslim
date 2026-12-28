package com.zadalmuslim.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class Dhikr(val text: String, val times: Int, val source: String)

class Chapter(val index: Int, val title: String, val group: Int, val items: List<Dhikr>)

class Adhkar private constructor(val groups: List<String>, val chapters: List<Chapter>) {
    val morning: Chapter get() = chapters.first { it.title == "أذكار الصباح" }
    val evening: Chapter get() = chapters.first { it.title == "أذكار المساء" }
    val sleep: Chapter get() = chapters.first { it.title == "أذكار النوم" }
    val afterPrayer: Chapter get() = chapters.first { it.title.startsWith("الأذكار بعد السلام") }

    companion object {
        @Volatile
        private var loaded: Adhkar? = null

        /** Loaded already, so that a screen can show it at once. */
        val ready: Adhkar? get() = loaded

        fun load(context: Context): Adhkar = loaded ?: synchronized(this) {
            loaded ?: read(context).also { loaded = it }
        }

        private fun read(context: Context): Adhkar {
            val root = JSONObject(context.assets.open("adhkar.json").bufferedReader().use { it.readText() })
            val chapters = root.getJSONArray("chapters").map(JSONArray::getJSONObject).mapIndexed { i, c ->
                Chapter(i, c.getString("t"), c.getInt("g"), c.getJSONArray("i").map(JSONArray::getJSONArray).map {
                    Dhikr(it.getString(0), it.getInt(1), it.optString(2))
                })
            }
            return Adhkar(root.getJSONArray("groups").map(JSONArray::getString), chapters)
        }

        private fun <T : Any> JSONArray.map(get: JSONArray.(Int) -> T): List<T> = List(length()) { i -> get(this, i) }
    }
}
