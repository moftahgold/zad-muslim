package com.zadalmuslim.app

import android.app.Application
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Adhkar
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.Home
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.Recordings
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.StreetMap
import com.zadalmuslim.app.data.deviceProtected
import com.zadalmuslim.app.ui.*
import com.zadalmuslim.core.*
import org.junit.Assume
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

/** Draws every screen and keeps the pictures in build/screens, by day and by night, on small and large phones. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
class ScreensTest(private val look: String) {
    @get:Rule
    val compose = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = (System.getProperty("looks") ?: "day,night,small,large,wide,land").split(',').map { arrayOf<Any>(it) }

        val benghazi = Home("بنغازي", "LY", Place(32.12, 20.07), "Africa/Tripoli")
    }

    @Before
    fun load() {
        Adhkar.load(app)
        TestMushaf.install(app)
        val qualifiers = when (look) {
            "small" -> "ar-rLY-ldrtl-w320dp-h533dp-hdpi"
            "wide" -> "ar-rLY-ldrtl-w800dp-h1180dp-mdpi"
            "land" -> "ar-rLY-ldrtl-w800dp-h360dp-land-hdpi"
            else -> "ar-rLY-ldrtl-w390dp-h844dp-xhdpi"
        }
        org.robolectric.RuntimeEnvironment.setQualifiers(qualifiers)
        if (look == "large") org.robolectric.RuntimeEnvironment.setFontScale(1.5f)
        if (look == "huge") org.robolectric.RuntimeEnvironment.setFontScale(2f)
    }

    private fun shot(name: String, waits: Int = 12, tap: String? = null, maker: String? = null, content: @Composable () -> Unit) {
        val only = System.getProperty("screens")
        Assume.assumeTrue(only.isNullOrEmpty() || name in only.split(','))
        compose.mainClock.autoAdvance = false
        maker?.let { org.robolectric.shadows.ShadowBuild.setManufacturer(it) }
        compose.setContent {
            ZadTheme(look == "night") {
                CompositionLocalProvider(LocalNav provides Nav(mutableStateListOf(Screen.HOME to 0)), content = content)
            }
        }
        // One after the other, for a screen that is some steps in.
        tap?.split('|')?.forEach {
            (if (it.startsWith('@')) compose.onNodeWithContentDescription(it.drop(1)) else compose.onNodeWithText(it)).performClick()
            compose.mainClock.advanceTimeBy(500)
        }
        // What is read from files comes from other threads.
        repeat(waits) {
            compose.mainClock.advanceTimeBy(200)
            Thread.sleep(60)
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
        }
        compose.mainClock.advanceTimeBy(1500)
        val picture = compose.onRoot().captureToImage().asAndroidBitmap()
        val file = File("build/screens/$name-$look.png")
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { picture.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val settings = Settings(home = benghazi, introDone = true)
    private val progress = ProgressState(day = 1, pagesToday = setOf(1, 2))

    @Composable
    private fun WithBar(screen: Screen, content: @Composable () -> Unit) =
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize()) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f)) { content() }
            BottomBar(screen) {}
        }

    @Test fun home() = shot("home") { WithBar(Screen.HOME) { HomeScreen(settings, progress) {} } }
    @Test fun adhan() = shot("adhan") {
        val event = Event(EventType.ADHAN, System.currentTimeMillis(), CivilDate(2026, 12, 28), Prayer.MAGHRIB.ordinal)
        AdhanScreen(event, com.zadalmuslim.app.alarm.AdhanState(event, true, 18_000, 50_000, 70), settings, {}, {}, {}, {}, {}, {})
    }
    @Test fun settingsScreen() = shot("settings") { SettingsScreen(settings) }
    @Test fun alerts() = shot("alerts") { AlertsScreen(settings) }
    @Test fun sound() = shot("sound") { SoundScreen(settings) }
    @Test fun soundFajr() = shot("soundFajr", tap = "أذان الفجر") { SoundScreen(settings) }
    private fun recordings(vararg own: Pair<String, Boolean>) {
        val folder = File(app.deviceProtected().filesDir, "adhan")
        folder.mkdirs()
        own.indices.forEach { File(folder, "$it").writeBytes(ByteArray(8)) }
        File(folder, "list.json").writeText(
            own.withIndex().joinToString(",", "[", "]") { (i, it) -> """{"id":"own_$i","name":"${it.first}","fajr":${it.second},"length":141000,"muezzin":"${if (i == 0) "afasy" else ""}"}""" },
        )
        app.zad.recordings = Recordings(app)
    }
    private val afasy = settings.copy(sound = AdhanSound("own_0", "مشاري العفاسي"))
    @Test fun soundOwn() {
        recordings("مشاري العفاسي" to false, "مؤذن مسجدنا" to false, "عبد الباسط عبد الصمد، أذان الفجر" to true)
        shot("soundOwn") { SoundScreen(afasy) }
    }
    @Test fun soundEdit() {
        // On its side the list of recordings is below the edge, where nothing can be pressed before scrolling.
        Assume.assumeTrue(look != "land")
        recordings("مشاري العفاسي" to false)
        shot("soundEdit", tap = "@عدّل مشاري العفاسي") { SoundScreen(afasy) }
    }
    @Test fun muezzins() = recordings("مشاري العفاسي" to false).run { shot("muezzins") { MuezzinsScreen(false) } }
    @Test fun muezzinsFajr() = shot("muezzinsFajr") { MuezzinsScreen(true) }
    @Test fun muezzinsGet() = shot("muezzinsGet", tap = "علي أحمد ملا|أضفه من المتصفح أو من ملفاتك") { MuezzinsScreen(false) }
    @Test fun muezzinsPage() = shot("muezzinsPage", tap = "علي أحمد ملا") { MuezzinsScreen(false) }
    @Test fun city() { Cities.load(app); shot("city") { CityScreen(settings) {} } }
    @Test fun match() = shot("match") { MatchScreen(settings.copy(adjustments = listOf(0, 0, 0, 2, 3, -1))) }
    @Test fun phone() = shot("phone") { PhoneScreen() }
    @Test fun intro() = shot("intro") { IntroScreen(settings) }
    @Test fun introHonor() = shot("introHonor", tap = "ابدأ|ليس الآن|ليس الآن|ليس الآن|ليس الآن", maker = "HONOR") { IntroScreen(settings, again = true) }
    @Test fun introBattery() = shot("introBattery", tap = "ابدأ|ليس الآن|ليس الآن|ليس الآن", maker = "HONOR") { IntroScreen(settings, again = true) }
    @Test fun introBubbles() = shot("introBubbles", tap = "ابدأ|ليس الآن|ليس الآن|ليس الآن|ليس الآن|ليس الآن", maker = "HONOR") { IntroScreen(settings, again = true) }
    @Test fun introReady() = shot("introReady", tap = "ابدأ|ليس الآن|ليس الآن|ليس الآن|ليس الآن|ليس الآن|ليس الآن", maker = "HONOR") { IntroScreen(settings, again = true) }
    @Test fun phoneHonor() = shot("phoneHonor", maker = "HONOR") { PhoneScreen() }
    @Test fun privacy() = shot("privacy") { PrivacyScreen() }
    @Test fun adhkar() = shot("adhkar") { WithBar(Screen.ADHKAR) { AdhkarScreen(settings, progress) } }
    @Test fun reader() = shot("reader") { ReaderScreen(Adhkar.load(app).evening.index, progress) }
    @Test fun tasbih() = shot("tasbih") { TasbihScreen(progress.copy(tasbih = progress.tasbih.copy(count = 12, today = 78))) }
    @Test fun track() = shot("track") { TrackScreen(settings, progress) }
    @Test fun quran() = shot("quran") { QuranScreen(progress.copy(mushaf = progress.mushaf.copy(marks = listOf(293))), 3) }
    private fun mushaf(name: String, answer: String, waits: Int = 12, tap: String? = null, wanted: Set<Int> = emptySet(), content: @Composable () -> Unit) {
        TestMushaf.server(answer).use { server ->
            TestMushaf.empty(app, server.address, wanted)
            shot(name, waits, tap, content = content)
        }
    }
    @Test fun quranFirst() = mushaf("quranFirst", "slow") { QuranScreen(progress, 1) }
    @Test fun quranFirstComing() = mushaf("quranFirstComing", "half", 30, tap = "قالون عن نافع|نزّلها كاملة الآن|نزّل الآن") {
        val own = remember { mutableStateOf(progress.mushaf) }
        Sheet("كيف تريد المصحف؟", {}, tall = false) { close -> HowToKeep(own.value, MushafPages.get(app, own.value.qalun), { own.value = it(own.value) }, close) }
    }
    @Test fun quranCost() = mushaf("quranCost", "good") {
        Sheet("نسخة المصحف", {}, tall = false) { WholeMushaf(MushafPages.get(app, true), asksCost = true) }
    }
    @Test fun quranOffline() = mushaf("quranOffline", "off", tap = "صفحة صفحة وأنا أقرأ") { QuranScreen(progress, 50) }
    @Test fun quranComing() = mushaf("quranComing", "slow", tap = "صفحة صفحة وأنا أقرأ") { QuranScreen(progress.copy(mushaf = progress.mushaf.copy(paper = 3)), 50) }
    @Test fun quranJuz() = mushaf("quranJuz", "good", tap = "الأجزاء") {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf, rememberMushafState(50), {}) {} }
    }
    @Test fun quranJuzComing() = mushaf("quranJuzComing", "half", 30, tap = "الأجزاء|نزّل الكل|نزّل الآن") {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf, rememberMushafState(50), {}) {} }
    }
    @Test fun quranLook() = shot("quranLook") {
        Sheet("نسخة المصحف", {}) { MushafLooks(progress.mushaf.copy(style = 1)) {} }
    }
    @Test fun quranTajweed() = shot("quranTajweed") { QuranScreen(progress.copy(mushaf = progress.mushaf.copy(style = 3)), 50) }
    @Test fun quranLookTajweed() = shot("quranLookTajweed") {
        Sheet("نسخة المصحف", {}) { MushafLooks(progress.mushaf.copy(style = 3)) {} }
    }
    @Test fun quranLookQalun() = shot("quranLookQalun") {
        Sheet("نسخة المصحف", {}) { MushafLooks(progress.mushaf.copy(style = 3, qalun = true)) {} }
    }
    @Test fun quranIndex() = shot("quranIndex") {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf.copy(page = 50), rememberMushafState(50), {}) {} }
    }
    @Test fun quranSearch() = shot("quranSearch", 40) {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf, rememberMushafState(50), {}, "يا أيها الناس") {} }
    }
    @Test fun quranSearchQalun() = shot("quranSearchQalun", 40) {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf.copy(qalun = true), rememberMushafState(50), {}, "الكتاب") {} }
    }
    @Test fun quranSearchOne() = shot("quranSearchOne", 40) {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf, rememberMushafState(50), {}, "سورة البقرة ٢٥٥") {} }
    }
    @Test fun quranSearchNone() = shot("quranSearchNone", 40) {
        Sheet("الفهرس", {}) { MushafIndex(progress.mushaf, rememberMushafState(50), {}, "كمبيوتر") {} }
    }
    @Test fun quranFound() = shot("quranFound", 40) {
        val state = rememberMushafState(42)
        LaunchedEffect(Unit) { state.goTo(42, 2 to 255) }
        MushafView(state, TestMushaf.whole(app, false), progress.mushaf.look, {}, Modifier.fillMaxSize())
    }
    @Test fun quranFoundFirst() = shot("quranFoundFirst", 40) {
        val state = rememberMushafState(1)
        LaunchedEffect(Unit) { state.goTo(1, 1 to 6) }
        MushafView(state, TestMushaf.whole(app, false), progress.mushaf.copy(paper = 3).look, {}, Modifier.fillMaxSize())
    }
    @Test fun qibla() = shot("qibla") { WithBar(Screen.QIBLA) { QiblaScreen(settings, preview = 80f) } }
    @Test fun qiblaSun() = shot("qiblaSun") { WithBar(Screen.QIBLA) { QiblaScreen(settings) } }
    @Test fun mosques() {
        StreetMap.shared = StreetMap(File("build/no-streets-${System.nanoTime()}")) { address ->
            if (address.endsWith("planet")) return@StreetMap """{"tiles":["https://streets.test/{z}-{x}-{y}"]}""".toByteArray()
            javaClass.getResourceAsStream("/streets/" + address.substringAfterLast('/'))?.use { it.readBytes() }
        }
        shot("mosques", 60) { WithBar(Screen.MOSQUES) { MosquesScreen(settings, preview = if (look == "day") Place(32.1150, 20.0690) else Place(32.1015, 20.0890)) } }
    }
    @Test fun mosquesOffline() {
        StreetMap.shared = StreetMap(File("build/no-streets")) { null }
        shot("mosquesOffline") { WithBar(Screen.MOSQUES) { MosquesScreen(settings) } }
    }
    @Test fun ramadan() = shot("ramadan") { RamadanScreen(settings) }
}
