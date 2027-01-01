package com.zadalmuslim.app.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Recording
import com.zadalmuslim.app.data.Recordings
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Plays a sound so that the user can judge it, the way it will sound at prayer time. */
internal class Preview(private val context: Context) {
    var playing by mutableStateOf<AdhanSound?>(null)
        private set
    var part by mutableFloatStateOf(0f)
        private set
    private var player: MediaPlayer? = null

    fun toggle(sound: AdhanSound, fajr: Boolean) {
        val again = playing == sound
        stop()
        if (again) return
        val fresh = MediaPlayer()
        try {
            fresh.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
            Sounds.open(context, sound, fajr, fresh)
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

/** Plays one sound at a time, and stops when its screen closes. */
@Composable
internal fun rememberPreview(): Preview {
    val context = LocalContext.current
    val preview = remember { Preview(context) }
    DisposableEffect(Unit) { onDispose(preview::stop) }
    LaunchedEffect(preview.playing) {
        while (isActive && preview.playing != null) {
            preview.tick()
            delay(200)
        }
    }
    return preview
}

/** Lets the user choose a sound file, beginning where a browser puts what it brings. */
@Composable
fun rememberAudioPicker(onNone: () -> Unit, onPicked: (Uri) -> Unit): () -> Unit {
    val pick = rememberLauncherForActivityResult(OpenAudio) { uri -> if (uri != null) onPicked(uri) }
    return {
        try {
            pick.launch(Unit)
        } catch (_: ActivityNotFoundException) {
            onNone()
        }
    }
}

private object OpenAudio : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "application/ogg", "video/mp4"))
        .apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                putExtra(
                    DocumentsContract.EXTRA_INITIAL_URI,
                    DocumentsContract.buildDocumentUri("com.android.providers.downloads.documents", "downloads"),
                )
            }
        }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? = intent?.data?.takeIf { resultCode == Activity.RESULT_OK }
}

/**
 * A short, plain list of the muezzins the app has. The one chosen calls every prayer, and Fajr with his own
 * Fajr adhan. [sent] and [onSentDone] are left from the recordings that other apps could send, which the app no longer keeps.
 */
@Composable
fun SoundScreen(settings: Settings, sent: Uri? = null, onSentDone: () -> Unit = {}) {
    val nav = LocalNav.current
    val change = rememberChange()
    val preview = rememberPreview()
    LaunchedEffect(sent) { if (sent != null) onSentDone() }
    val chosen = Sounds.muezzin(settings.sound)

    Page("صوت الأذان", nav::back, 250.dp, hero = {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 76.dp, bottom = 22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val value = AdhanSound(chosen.id)
                val on = preview.playing == value
                RoundButton(
                    if (on) R.drawable.ic_pause else R.drawable.ic_play, if (on) "أوقف" else "استمع إلى ${chosen.name}",
                    { preview.toggle(value, false) }, background = palette.button, color = palette.onButton, size = 72.dp, iconSize = 30.dp,
                )
                Column(Modifier.weight(1f)) {
                    Text(chosen.name, size = 21.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    Text("لكل الصلوات، والفجر بأذان الفجر", size = 15.sp)
                }
            }
            ProgressLine(preview.part, Modifier.padding(top = 18.dp), track = palette.tint)
        }
    }) {
        section("list") {
            Card {
                for (sound in Sounds.builtin()) {
                    val value = AdhanSound(sound.id)
                    val about = if (sound.fajr != null) "${sound.about}، ومعه أذان الفجر" else sound.about
                    SoundRow(sound.name, about, chosen.id == sound.id, preview.playing == value, { change { Sounds.choose(it, value) } }) {
                        preview.toggle(value, false)
                    }
                }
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

@Composable
private fun SoundRow(
    name: String,
    about: String,
    on: Boolean,
    playing: Boolean,
    onChoose: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onPlay: () -> Unit,
) = Row(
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
    if (onEdit != null) RoundButton(R.drawable.ic_edit, "عدّل $name", onEdit, background = Color.Transparent, color = palette.muted, iconSize = 20.dp)
    RoundButton(if (playing) R.drawable.ic_pause else R.drawable.ic_play, if (playing) "أوقف" else "استمع إلى $name", onPlay, background = palette.ground, color = palette.accent, iconSize = 20.dp)
}
