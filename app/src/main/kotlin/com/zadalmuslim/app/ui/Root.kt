package com.zadalmuslim.app.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.alarm.Events
import com.zadalmuslim.app.data.Adhkar
import com.zadalmuslim.app.data.Night
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.zad

/** Changes a setting. When it decides when the phone speaks up, the alarms follow at once. */
@Composable
fun rememberChange(): ((Settings) -> Settings) -> Unit {
    val context = LocalContext.current
    return androidx.compose.runtime.remember(context) {
        { change ->
            val store = context.zad.settings
            val before = store.current
            val after = store.update(change)
            if (before.alerts != after.alerts || before.calculation != after.calculation || before.home != after.home || before.clock24 != after.clock24) {
                Alarms.armAll(context)
                if (before.alerts.silence != after.alerts.silence) Events.catchUp(context, System.currentTimeMillis(), started = false)
            }
        }
    }
}

@Composable
fun NightButton() {
    val change = rememberChange()
    val dark = palette.dark
    RoundButton(if (dark) R.drawable.ic_sun else R.drawable.ic_moon, if (dark) "الوضع النهاري" else "الوضع الليلي", {
        change { it.copy(night = if (dark) Night.LIGHT else Night.DARK) }
    })
}

/** The settings, a tap away from every screen: at the top, on the left. It stays away on the settings themselves. */
@Composable
fun SettingsButton(background: androidx.compose.ui.graphics.Color = palette.pill) {
    val nav = LocalNav.current
    if (nav.now.first != Screen.SETTINGS) RoundButton(R.drawable.ic_settings, "الإعدادات", { nav.open(Screen.SETTINGS) }, background = background)
}

@Composable
fun ZadRoot(request: String?, onRequestDone: () -> Unit, adhan: Uri? = null, onAdhanDone: () -> Unit = {}) {
    val context = LocalContext.current
    val settings by context.zad.settings.flow.collectAsStateWithLifecycle()
    val dark = isNight(settings.night)
    val activity = LocalActivity.current
    SideEffect {
        activity?.window?.let {
            WindowCompat.getInsetsController(it, it.decorView).run {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    ZadTheme(dark, settings.accent, settings.pattern) {
        if (!settings.introDone) {
            Box(Modifier.fillMaxSize().background(palette.ground).imePadding()) { IntroScreen(settings) }
            return@ZadTheme
        }
        // Set up in an older version, or on another phone, while this one still holds something back.
        if (settings.askedIn != remember { Phone.installedAt(context) }) {
            val held = remember { needs(context).any { !it.optional && it.granted(context) != true } }
            if (held && request == null && adhan == null) {
                Box(Modifier.fillMaxSize().background(palette.ground)) { IntroScreen(settings, again = true) }
                return@ZadTheme
            }
        }
        val nav = rememberSaveable(saver = Nav.saver) { Nav(mutableStateListOf(Screen.HOME to 0)) }
        LaunchedEffect(request) {
            when (request) {
                null -> return@LaunchedEffect
                MainActivity.OPEN_MORNING -> nav.open(Screen.READER, Adhkar.load(context).morning.index)
                MainActivity.OPEN_EVENING -> nav.open(Screen.READER, Adhkar.load(context).evening.index)
                MainActivity.OPEN_PHONE -> nav.open(Screen.PHONE)
                MainActivity.OPEN_KAHF -> nav.open(Screen.QURAN, Surahs.firstPage[Surahs.KAHF - 1])
            }
            onRequestDone()
        }
        // A recording sent from another app, such as a browser or a file list.
        LaunchedEffect(adhan) { if (adhan != null) nav.open(Screen.SOUND) }
        BackHandler(nav.canGoBack) { nav.back() }
        FollowLocation(settings)
        CompositionLocalProvider(LocalNav provides nav) {
            // The mushaf keeps its size under a keyboard. Only the sheet over it moves up.
            val room = if (nav.now.first == Screen.QURAN) Modifier else Modifier.imePadding()
            Backdrop(Modifier.fillMaxSize(), pattern = false) { Column(Modifier.fillMaxSize().then(room)) {
                val saved = rememberSaveableStateHolder()
                AnimatedContent(
                    nav.now, Modifier.weight(1f),
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                    label = "screen",
                ) { (screen, argument) ->
                    saved.SaveableStateProvider("$screen $argument") { Box(Modifier.fillMaxSize()) { Show(screen, argument, settings, adhan, onAdhanDone) } }
                }
                if (nav.now.first in TABS && !isTyping()) BottomBar(nav.now.first, nav::tab)
            } }
        }
    }
}

// The mushaf keeps the bar too, so that the other screens are one tap away.
private val TABS = setOf(Screen.HOME, Screen.QURAN, Screen.QIBLA, Screen.ADHKAR, Screen.MOSQUES)

@Composable
private fun Show(screen: Screen, argument: Int, settings: Settings, adhan: Uri?, onAdhanDone: () -> Unit) {
    val context = LocalContext.current
    val nav = LocalNav.current
    val change = rememberChange()
    val progress by context.zad.progress.flow.collectAsStateWithLifecycle()
    when (screen) {
        Screen.HOME -> HomeScreen(settings, progress) { prayer ->
            change { s -> s.copy(alerts = s.alerts.copy(bells = s.alerts.bells.mapIndexed { i, on -> if (i == prayer.ordinal) !on else on })) }
        }
        Screen.QURAN -> QuranScreen(progress, argument)
        Screen.QIBLA -> QiblaScreen(settings)
        Screen.ADHKAR -> AdhkarScreen(settings, progress)
        Screen.MOSQUES -> MosquesScreen(settings)
        Screen.READER -> ReaderScreen(argument, progress)
        Screen.TASBIH -> TasbihScreen(progress)
        Screen.TRACK -> TrackScreen(settings, progress)
        Screen.RAMADAN -> RamadanScreen(settings)
        Screen.OCCASIONS -> OccasionsScreen(settings)
        Screen.SETTINGS -> SettingsScreen(settings)
        Screen.ALERTS -> AlertsScreen(settings)
        Screen.SOUND -> SoundScreen(settings, adhan, onAdhanDone)
        Screen.CITY -> CityScreen(settings) { nav.back() }
        Screen.MATCH -> MatchScreen(settings)
        Screen.PHONE -> PhoneScreen()
        Screen.MUEZZINS -> MuezzinsScreen(argument == 1)
        Screen.PRIVACY -> PrivacyScreen()
    }
}
