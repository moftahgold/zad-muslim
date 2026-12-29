package com.zadalmuslim.app.data

import android.content.Context

/** A verse in the script of the mushaf. [page] is where it begins. */
class QuranVerse(val surah: Int, val ayah: Int, val page: Int, private val letters: String, private val words: List<String>) {
    /** Put together only when it is asked for, as few of the verses are ever shown. */
    val text: String get() = spell(letters, words)
}

/** The words that [letters] stand for. The first word is U+0100, as in tools/make_text.py. */
private fun spell(letters: String, words: List<String>) = buildString(letters.length * 8) {
    for (letter in letters) {
        if (isNotEmpty()) append(' ')
        append(words[letter - '\u0100'])
    }
}

/** A verse that holds the wanted words, which are those in [words], counted from zero. None are, if it was asked for by number. */
class FoundVerse(val verse: QuranVerse, val words: IntRange) {
    /** The part of the verse around the words, and the place of the words in it. */
    fun excerpt(before: Int = 5, after: Int = 9): Pair<String, IntRange> {
        if (words.isEmpty()) return verse.text to IntRange.EMPTY
        val all = verse.text.split(' ')
        val from = (words.first - before).takeIf { it > 2 } ?: 0
        val to = (words.last + after).takeIf { it < all.size - 3 } ?: all.lastIndex
        val start = if (from > 0) "… " else ""
        val head = start + all.subList(from, words.first).joinToString("") { "$it " }
        val middle = all.subList(words.first, words.last + 1).joinToString(" ")
        val tail = all.subList(words.last + 1, to + 1).joinToString("") { " $it" } + if (to < all.lastIndex) " …" else ""
        return head + middle + tail to head.length..head.length + middle.length
    }
}

/**
 * The words of one riwayah, to search in. tools/make_text.py makes the file from the text that the King Fahd
 * Complex publishes, and tells how it is laid out: every word once, in the script of the mushaf and in the
 * spelling people type, and then the verses with one letter for each word.
 */
class QuranText private constructor(lines: Iterator<String>) {
    private val plain = ArrayList<String>(6236)
    val verses: List<QuranVerse>

    init {
        val typed = ArrayList<String>()
        val written = ArrayList<String>()
        for (line in lines.asSequence().takeWhile { it.isNotEmpty() }) {
            val forms = line.split('\t')
            for (i in 1 until forms.size) {
                typed += forms[0]
                written += forms[i]
            }
        }
        verses = lines.asSequence().map { line ->
            val part = line.split('\t')
            plain += spell(part[3], typed)
            QuranVerse(part[0].toInt(), part[1].toInt(), part[2].toInt(), part[3], written)
        }.toList()
    }

    /** The two ways to read a place where the mushaf writes one word and people write one or two. */
    private val apart = plain.map { it.replace('_', ' ') }
    private val joined = plain.map { it.replace("_", "") }

    fun find(term: String): List<FoundVerse> {
        val wanted = plainOf(term)
        if (wanted.length < SHORTEST) return emptyList()
        return verses.indices.mapNotNull { i ->
            place(apart[i], wanted, plain[i])?.let { FoundVerse(verses[i], it) }
                ?: place(joined[i], wanted, joined[i])?.let { FoundVerse(verses[i], it) }
        }
    }

    fun verse(surah: Int, ayah: Int): QuranVerse? = verses.firstOrNull { it.surah == surah && it.ayah == ayah }

    /** Which words hold [wanted]. A place where a word begins with it is better than one inside a word. */
    private fun place(text: String, wanted: String, spaced: String): IntRange? {
        val inside = text.indexOf(wanted)
        if (inside < 0) return null
        val at = if (inside == 0 || text[inside - 1] == ' ') inside else text.indexOf(" $wanted").let { if (it < 0) inside else it + 1 }
        fun wordAt(end: Int) = (0 until end).count { spaced[it] == ' ' }
        return wordAt(at)..wordAt(at + wanted.length)
    }

    companion object {
        /** Fewer letters than this are in most of the verses. */
        const val SHORTEST = 3
        private val open = HashMap<Boolean, QuranText>()

        @Synchronized
        fun open(context: Context, qalun: Boolean): QuranText = open.getOrPut(qalun) {
            context.assets.open(if (qalun) "mushaf/qalun.txt" else "mushaf/hafs.txt").bufferedReader().useLines { QuranText(it.iterator()) }
        }

        /** Letters alone, without marks and with one form for each, so that every way of writing a word finds it. */
        fun plainOf(term: String): String = Cities.plain(term).replace(Regex("[^\u0621-\u063A\u0641-\u064A ]"), "")
            .replace(Regex("(^| )\u0621\u0627"), "$1\u0627").replace(Regex(" +"), " ").trim()
    }
}
