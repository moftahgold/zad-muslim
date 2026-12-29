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

/** [sent] is a recording from another app, to be named and kept. */
@Composable
fun SoundScreen(settings: Settings, sent: Uri? = null, onSentDone: () -> Unit = {}) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val change = rememberChange()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var message by remember { mutableStateOf("") }
    val fajr = tab == 1
    val chosen = Sounds.at(if (fajr) Prayer.FAJR else null, settings)
    // With an adhan of the app for the others, Fajr has its own from the start.
    val canFollow = fajr && Sounds.find(settings.sound)?.fajr == null
    val follows = canFollow && settings.fajrSound == null
    val recordings by context.zad.recordings.flow.collectAsStateWithLifecycle()
    val preview = rememberPreview()
    var picked by remember { mutableStateOf<Uri?>(null) }
    var editing by remember { mutableStateOf<Recording?>(null) }

    fun choose(sound: AdhanSound?) = change { if (sound == null) it.copy(fajrSound = null) else Sounds.choose(it, sound, fajr) }

    val pick = rememberAudioPicker(onNone = { message = "لا يوجد في هاتفك تطبيق للملفات" }) {
        message = ""
        preview.stop()
        picked = it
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
                    { preview.toggle(chosen, fajr) }, background = palette.button, color = palette.onButton, size = 72.dp, iconSize = 30.dp,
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
        section("add") {
            Card(color = palette.amberCard) {
                SettingRow(
                    "مشاهير المؤذنين", if (fajr) "العفاسي وعبد الباسط والطرابلسي وغيرهم" else "علي ملا والعفاسي وعبد الباسط وغيرهم",
                    R.drawable.ic_mic, amber = true, onClick = { nav.open(Screen.MUEZZINS, tab) },
                ) { Chevron(palette.amber) }
                SettingRow(
                    if (fajr) "أضف أذان الفجر من هاتفك" else "أضف أذانًا من هاتفك", "أي ملف صوتي، ويعمل بعدها بلا إنترنت",
                    R.drawable.ic_file_in, amber = true, last = true, onClick = pick,
                ) { Chevron(palette.amber) }
            }
            if (message.isNotEmpty()) {
                Text(message, Modifier.padding(horizontal = 6.dp, vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, FontWeight.Medium, palette.accent)
            }
            Gap(10.dp)
        }
        section("list") {
            Card {
                if (canFollow) {
                    SoundRow("مثل باقي الصلوات", Sounds.name(settings.sound), follows, false, { choose(null) }) {
                        preview.toggle(settings.sound, fajr = true)
                    }
                }
                val current = chosen.takeUnless { follows }
                for (recording in recordings.filter { it.fajr == fajr }) {
                    val value = AdhanSound(recording.id, recording.name)
                    SoundRow(
                        recording.name, listOf("أضفته أنت", Words.length(recording.length)).filter { it.isNotEmpty() }.joinToString("، "),
                        current?.id == recording.id, preview.playing == value, { choose(value) }, onEdit = {
                            preview.stop()
                            editing = recording
                        },
                    ) { preview.toggle(value, fajr) }
                }
                for (sound in Sounds.builtin(fajr)) {
                    val value = AdhanSound(sound.id)
                    SoundRow(sound.name, sound.about, current?.id == sound.id, preview.playing == value, { choose(value) }) { preview.toggle(value, fajr) }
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
    (picked ?: sent)?.let { source ->
        AddSheet(source, fajr, onClose = {
            if (picked != null) picked = null else onSentDone()
        }) { recording ->
            tab = if (recording.fajr) 1 else 0
            change { Sounds.choose(it, AdhanSound(recording.id, recording.name), recording.fajr) }
            message = "أُضيف «${recording.name}»، وسيُسمع عند الأذان"
        }
    }
    editing?.let { EditSheet(it, settings, change) { editing = null } }
}

/** Names a recording and says for which prayers it is, then copies it into the app. */
@Composable
private fun AddSheet(source: Uri, forFajr: Boolean, onClose: () -> Unit, onAdded: (Recording) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable(source) { mutableStateOf(nameOf(context, source)) }
    var fajr by rememberSaveable(source) { mutableStateOf(forFajr) }
    var problem by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    Sheet("أذان جديد", onClose, tall = false) { close ->
        NameField(name) { name = it }
        FajrRow(fajr) { fajr = it }
        if (problem) {
            Text(
                "تعذّر تشغيل هذا الملف. جرّب ملفًا بصيغة MP3 أو M4A.",
                Modifier.padding(horizontal = 6.dp, vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, FontWeight.Medium, palette.amber,
            )
        }
        MainButton(if (busy) "نضيف التسجيل" else "أضفه واستعمله", {
            if (!busy) scope.launch {
                busy = true
                val added = withContext(Dispatchers.IO) {
                    try {
                        context.zad.recordings.add(context, source, name, fajr)
                    } catch (_: IOException) {
                        null
                    }
                }
                busy = false
                problem = added == null
                if (added != null) {
                    onAdded(added)
                    close()
                }
            }
        }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp))
    }
}

@Composable
private fun EditSheet(recording: Recording, settings: Settings, change: ((Settings) -> Settings) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var name by rememberSaveable { mutableStateOf(recording.name) }
    var fajr by rememberSaveable { mutableStateOf(recording.fajr) }
    Sheet("تعديل التسجيل", onClose, tall = false) { close ->
        NameField(name) { name = it }
        FajrRow(fajr) { fajr = it }
        if (recording.credit.isNotEmpty()) Text(recording.credit, Modifier.padding(horizontal = 6.dp, vertical = 6.dp), 13.sp, color = palette.muted)
        MainButton("احفظ", {
            val next = recording.copy(name = name.trim().ifEmpty { recording.name }, fajr = fajr)
            context.zad.recordings.change(next)
            // One that moved to the other list no longer sounds where it was chosen.
            fun AdhanSound.renamed() = if (id == recording.id) copy(customName = next.name) else this
            change { s ->
                s.copy(
                    sound = if (fajr && s.sound.id == recording.id) AdhanSound() else s.sound.renamed(),
                    fajrSound = if (!fajr && s.fajrSound?.id == recording.id) null else s.fajrSound?.renamed(),
                )
            }
            close()
        }, Modifier.fillMaxWidth().padding(top = 8.dp))
        val used = settings.sound.id == recording.id || settings.fajrSound?.id == recording.id
        SoftButton(if (used) "احذفه وعد إلى أذان التطبيق" else "احذف التسجيل", {
            change { s -> s.copy(sound = if (s.sound.id == recording.id) AdhanSound() else s.sound, fajrSound = s.fajrSound?.takeUnless { it.id == recording.id }) }
            context.zad.recordings.remove(recording.id)
            close()
        }, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 16.dp), 52.dp, color = palette.amber)
    }
}

@Composable
private fun NameField(name: String, onChange: (String) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
    val stopTyping = rememberStopTyping()
    Text("اسم المؤذن", size = 14.sp, color = palette.muted)
    BasicTextField(
        name, { onChange(it.take(Recordings.NAME_LENGTH)) },
        Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 52.dp).clip(RoundedCornerShape(12.dp)).background(palette.card)
            .padding(horizontal = 16.dp, vertical = 12.dp).semantics { contentDescription = "اسم المؤذن" },
        textStyle = TextStyle(color = palette.ink, fontSize = 17.sp, fontFamily = Plex, textDirection = TextDirection.Content),
        singleLine = true,
        cursorBrush = SolidColor(palette.gold),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { stopTyping() }),
    )
}

@Composable
private fun FajrRow(on: Boolean, onChange: (Boolean) -> Unit) = Box(Modifier.padding(horizontal = 6.dp)) {
    SettingRow("أذان الفجر", "فيه «الصلاة خير من النوم»، فيُسمع للفجر وحده", last = true) { Switch(on, "أذان الفجر", onChange) }
}

/** The name of a file is often all there is to go by: without its ending, and with spaces for the marks between words. */
private fun nameOf(context: Context, uri: Uri): String {
    val name = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    } catch (_: RuntimeException) {
        // Another app answers here, and it may not.
        null
    }
    return name?.substringBeforeLast('.')?.replace('_', ' ')?.replace('-', ' ')?.trim()?.take(60)?.ifEmpty { null } ?: "تسجيل من هاتفك"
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
