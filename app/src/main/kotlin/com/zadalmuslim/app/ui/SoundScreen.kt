package com.zadalmuslim.app.ui

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.core.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Plays a sound so that the user can judge it, the way it will sound at prayer time. */
private class Preview(private val context: android.content.Context) {
    var playing by mutableStateOf<AdhanSound?>(null)
        private set
    var part by mutableFloatStateOf(0f)
        private set
    private var player: MediaPlayer? = null

    fun toggle(sound: AdhanSound, fajr: Boolean, ownFajr: Boolean = fajr) {
        val again = playing == sound
        stop()
        if (again) return
        val fresh = MediaPlayer()
        try {
            fresh.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            Sounds.open(context, sound, fajr, ownFajr, fresh)
            fresh.setOnCompletionListener { stop() }
            fresh.start()
            player = fresh
            playing = sound
        } catch (_: Exception) {
            fresh.release()
        }
    }

    fun tick() {
        val p = player ?: return
        part = if (p.duration > 0) p.currentPosition / p.duration.toFloat() else 0f
    }

    fun stop() {
        player?.release()
        player = null
        playing = null
        part = 0f
    }
}

@Composable
fun SoundScreen(settings: Settings) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val change = rememberChange()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    val fajr = tab == 1
    val chosen = Sounds.at(if (fajr) Prayer.FAJR else null, settings)
    // With an adhan of the app for the others, Fajr has its own from the start.
    val canFollow = fajr && Sounds.find(settings.sound)?.fajr == null
    val follows = canFollow && settings.fajrSound == null
    val preview = remember { Preview(context) }
    DisposableEffect(Unit) { onDispose(preview::stop) }
    LaunchedEffect(preview.playing) {
        while (isActive && preview.playing != null) {
            preview.tick()
            delay(200)
        }
    }

    fun choose(sound: AdhanSound?) = change { if (fajr) it.copy(fajrSound = sound) else it.copy(sound = sound ?: AdhanSound()) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        preview.stop()
        scope.launch {
            message = "نضيف التسجيل"
            val name = withContext(Dispatchers.IO) {
                try {
                    Sounds.addCustom(context, uri, fajr)
                    nameOf(context, uri)
                } catch (_: IOException) {
                    null
                } catch (_: SecurityException) {
                    null
                }
            }
            message = if (name == null) "تعذّر تشغيل هذا الملف. جرّب ملفًا بصيغة MP3 أو M4A." else "أُضيف التسجيل، وسيُسمع عند الأذان"
            if (name != null) choose(AdhanSound(AdhanSound.CUSTOM, name))
        }
    }

    Page("صوت الأذان", nav::back, 300.dp, hero = {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 76.dp, bottom = 22.dp)) {
            Switcher(listOf("الصلوات", "أذان الفجر"), tab, {
                preview.stop()
                message = ""
                tab = it
            })
            Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val on = preview.playing == chosen
                RoundButton(
                    if (on) R.drawable.ic_pause else R.drawable.ic_play, if (on) "أوقف" else "استمع إلى ${Sounds.name(chosen)}",
                    { preview.toggle(chosen, fajr, ownFajr = fajr && !follows) }, background = palette.button, color = palette.onButton, size = 72.dp, iconSize = 30.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(Sounds.name(chosen), size = 21.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        when {
                            follows -> "مثل باقي الصلوات"
                            fajr -> "للفجر وحده"
                            Sounds.at(Prayer.FAJR, settings) != settings.sound -> "للظهر والعصر والمغرب والعشاء"
                            else -> "لكل الصلوات"
                        },
                        size = 15.sp,
                    )
                }
            }
            ProgressLine(preview.part, Modifier.padding(top = 18.dp), track = palette.ground)
        }
    }) {
        section("list") {
            Card {
                if (canFollow) {
                    SoundRow("مثل باقي الصلوات", Sounds.name(settings.sound), follows, false, { choose(null) }) {
                        preview.toggle(settings.sound, fajr = true, ownFajr = false)
                    }
                }
                val current = chosen.takeUnless { follows }
                for (sound in Sounds.builtin(fajr)) {
                    val value = AdhanSound(sound.id)
                    SoundRow(sound.name, sound.about, current?.id == sound.id, preview.playing == value, { choose(value) }) { preview.toggle(value, fajr) }
                }
                if (current?.id == AdhanSound.CUSTOM) {
                    SoundRow(current.customName, "تسجيل أضفته من هاتفك", true, preview.playing == current, {}) { preview.toggle(current, fajr) }
                }
            }
            Gap(10.dp)
            Card(color = palette.amberCard) {
                SettingRow(
                    if (fajr) "أضف أذان الفجر من هاتفك" else "أضف أذان مؤذنك من هاتفك",
                    "اختر ملفًا صوتيًا، ويعمل بعدها بلا إنترنت", R.drawable.ic_file_in, amber = true, last = true,
                    onClick = {
                        try {
                            pick.launch(arrayOf("audio/*", "application/ogg"))
                        } catch (_: android.content.ActivityNotFoundException) {
                            message = "لا يوجد في هاتفك تطبيق للملفات"
                        }
                    },
                ) { Chevron(palette.amber) }
            }
            if (message.isNotEmpty()) {
                Text(message, Modifier.padding(horizontal = 6.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, FontWeight.Medium, palette.accent)
            }
            Gap(10.dp)
            Card {
                VolumeRow(settings, change)
                Line()
                SettingRow("يبدأ خافتًا", "ثم يرتفع إلى المستوى الذي اخترته", last = true) {
                    Switch(settings.fadeIn, "يبدأ خافتًا") { on -> change { it.copy(fadeIn = on) } }
                }
            }
        }
    }
}

private fun nameOf(context: android.content.Context, uri: Uri): String {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
    return name?.substringBeforeLast('.')?.trim()?.take(60)?.ifEmpty { null } ?: "تسجيل من هاتفك"
}

@Composable
private fun SoundRow(name: String, about: String, on: Boolean, playing: Boolean, onChoose: () -> Unit, onPlay: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(12.dp)).background(if (on) palette.tint else palette.card)
        .heightIn(min = 64.dp).padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Row(
        Modifier.weight(1f).selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onChoose).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).background(palette.ground, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (on) R.drawable.ic_check else R.drawable.ic_volume, 21.dp, palette.accent)
        }
        Column {
            Text(name, size = 16.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2)
            Text(about, size = 13.sp, color = palette.muted)
        }
    }
    RoundButton(if (playing) R.drawable.ic_pause else R.drawable.ic_play, if (playing) "أوقف" else "استمع إلى $name", onPlay, background = palette.ground, color = palette.accent, iconSize = 20.dp)
}
