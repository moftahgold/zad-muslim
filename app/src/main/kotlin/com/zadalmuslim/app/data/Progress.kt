package com.zadalmuslim.app.data

import android.content.Context
import androidx.core.content.edit
import com.zadalmuslim.core.CivilDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone

/** What was done on one day. */
data class DayRecord(val pages: Int = 0, val morning: Boolean = false, val evening: Boolean = false)

data class Mushaf(
    val qalun: Boolean = false,
    /** A style of [MushafLook]. */
    val style: Int = 0,
    val paper: Int = 1,
    val page: Int = 1,
    val marks: List<Int> = emptyList(),
) {
    /** The colours of tajweed follow the reading of Hafs, so the pages of Qalun stay plain. */
    val look: MushafLook get() = MushafLook(if (qalun && style == MushafLook.TAJWEED) MushafLook.PLAIN else style, paper)
}

data class Tasbih(val kind: Int = 0, val count: Int = 0, val today: Int = 0, val vibrate: Boolean = true)

data class ProgressState(
    /** The day that [counts], [pagesToday] and [Tasbih.today] belong to. */
    val day: Long = 0,
    /** How often each dhikr of a chapter was said today, by the number of the chapter. */
    val counts: Map<Int, List<Int>> = emptyMap(),
    val pagesToday: Set<Int> = emptySet(),
    val goal: Int = 5,
    val history: Map<Long, DayRecord> = emptyMap(),
    val mushaf: Mushaf = Mushaf(),
    val tasbih: Tasbih = Tasbih(),
    /** Size of adhkar text, 0 to 4. */
    val textSize: Int = 1,
)

/** Reading and adhkar progress. It stays on the phone. */
class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(parse(prefs.getString("state", null)))

    val flow: StateFlow<ProgressState> get() = state

    /** The state as it is today: yesterday's counters do not carry over. */
    val current: ProgressState get() = state.value.onDay(today())

    fun refreshDay() = update { it }

    @Synchronized
    fun update(change: (ProgressState) -> ProgressState) {
        val next = change(current)
        if (next == state.value) return
        state.value = next
        prefs.edit { putString("state", write(next)) }
    }

    fun count(chapter: Chapter, item: Int, value: Int, adhkar: Adhkar) = update { s ->
        val old = s.counts[chapter.index] ?: List(chapter.items.size) { 0 }
        val counts = old.toMutableList().also { it[item] = value.coerceIn(0, chapter.items[item].times) }
        val done = chapter.items.indices.all { counts[it] >= chapter.items[it].times }
        val next = s.copy(counts = s.counts + (chapter.index to counts))
        when {
            !done -> next
            chapter.index == adhkar.morning.index -> next.record { it.copy(morning = true) }
            chapter.index == adhkar.evening.index -> next.record { it.copy(evening = true) }
            else -> next
        }
    }

    fun clear(chapter: Chapter) = update { it.copy(counts = it.counts - chapter.index) }

    fun readPage(page: Int) = update { s ->
        if (page in s.pagesToday) return@update s
        val pages = s.pagesToday + page
        s.copy(pagesToday = pages).record { it.copy(pages = pages.size) }
    }

    /** "I read a page" without opening it, for people who read from paper. Counted below zero so it never hides a real page. */
    fun readPaperPage() = update { s ->
        val pages = s.pagesToday + (minOf(0, s.pagesToday.minOrNull() ?: 0) - 1)
        s.copy(pagesToday = pages).record { it.copy(pages = pages.size) }
    }

    private fun today(): Long = CivilDate.at(System.currentTimeMillis(), TimeZone.getDefault()).epochDay

    private fun ProgressState.onDay(today: Long): ProgressState =
        if (day == today) this
        else copy(day = today, counts = emptyMap(), pagesToday = emptySet(), tasbih = tasbih.copy(count = 0, today = 0))

    private fun ProgressState.record(change: (DayRecord) -> DayRecord): ProgressState =
        copy(history = (history + (day to change(history[day] ?: DayRecord()))).filterKeys { it > day - DAYS_KEPT })

    fun export(): String = write(state.value)

    /** False when [text] is not a copy that this app made. */
    fun import(text: String): Boolean {
        if (!isCopy(text)) return false
        val restored = parse(text)
        update { restored.onDay(today()) }
        return true
    }

    fun wipe() {
        prefs.edit(commit = true) { clear() }
        state.value = ProgressState()
    }

    companion object {
        private const val DAYS_KEPT = 60

        fun write(s: ProgressState): String = JSONObject()
            .put("day", s.day)
            .put("counts", JSONObject().also { o -> s.counts.forEach { (k, v) -> o.put("$k", JSONArray(v)) } })
            .put("pages", JSONArray(s.pagesToday.toList()))
            .put("goal", s.goal)
            .put("history", JSONObject().also { o ->
                s.history.forEach { (k, v) -> o.put("$k", JSONArray(listOf(v.pages, if (v.morning) 1 else 0, if (v.evening) 1 else 0))) }
            })
            .put("qalun", s.mushaf.qalun).put("style", s.mushaf.style).put("paper", s.mushaf.paper)
            .put("page", s.mushaf.page).put("marks", JSONArray(s.mushaf.marks))
            .put("tasbih", JSONArray(listOf(s.tasbih.kind, s.tasbih.count, s.tasbih.today, if (s.tasbih.vibrate) 1 else 0)))
            .put("textSize", s.textSize)
            .toString()

        private fun isCopy(text: String): Boolean = try {
            JSONObject(text).run { has("day") && has("marks") && has("tasbih") }
        } catch (_: org.json.JSONException) {
            false
        }

        fun parse(text: String?): ProgressState {
            if (text == null) return ProgressState()
            return try {
                val o = JSONObject(text)
                val tasbih = o.optJSONArray("tasbih").ints()
                ProgressState(
                    day = o.optLong("day"),
                    counts = o.optJSONObject("counts").entries { getJSONArray(it).ints() }.mapKeys { it.key.toInt() },
                    pagesToday = o.optJSONArray("pages").ints().toSet(),
                    goal = o.optInt("goal", 5).coerceIn(1, 60),
                    history = o.optJSONObject("history").entries { getJSONArray(it).ints() }
                        .map { (k, v) -> k.toLong() to DayRecord(v[0], v[1] == 1, v[2] == 1) }.toMap(),
                    mushaf = Mushaf(
                        o.optBoolean("qalun"), o.optInt("style").coerceIn(0, 3), o.optInt("paper", 1).coerceIn(0, 3),
                        o.optInt("page", 1).coerceIn(1, 604), o.optJSONArray("marks").ints().filter { it in 1..604 },
                    ),
                    tasbih = if (tasbih.size == 4) Tasbih(tasbih[0].coerceIn(0, 3), tasbih[1].coerceIn(0, 33), tasbih[2], tasbih[3] == 1) else Tasbih(),
                    textSize = o.optInt("textSize", 1).coerceIn(0, 4),
                )
            } catch (_: org.json.JSONException) {
                ProgressState()
            }
        }

        private fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else List(length()) { getInt(it) }

        private fun <T : Any> JSONObject?.entries(get: JSONObject.(String) -> T): Map<String, T> {
            if (this == null) return emptyMap()
            return keys().asSequence().associateWith { key -> get(this, key) }
        }
    }
}
