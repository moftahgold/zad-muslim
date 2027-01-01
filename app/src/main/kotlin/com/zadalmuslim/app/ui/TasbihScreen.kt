package com.zadalmuslim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.Tasbih
import com.zadalmuslim.app.zad
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val ROUND = 33
private val kinds = listOf("تسبيح", "حمد", "تكبير", "استغفار")
private val words = listOf("سُبْحَانَ اللَّهِ", "الْحَمْدُ لِلَّهِ", "اللَّهُ أَكْبَرُ", "أَسْتَغْفِرُ اللَّهَ")

/** One more. After a full round the next of the three starts by itself, as after prayer. */
internal fun Tasbih.next(): Tasbih =
    if (count >= ROUND) copy(kind = if (kind < 2) kind + 1 else kind, count = 1, today = today + 1) else copy(count = count + 1, today = today + 1)

@Composable
fun TasbihScreen(progress: ProgressState) {
    val nav = LocalNav.current
    val store = LocalContext.current.zad.progress
    val haptic = LocalHapticFeedback.current
    val tasbih = progress.tasbih
    // What "start again" took away, so that a slip of the thumb can be undone.
    var before by remember(tasbih.kind) { mutableIntStateOf(0) }
    fun change(edit: (Tasbih) -> Tasbih) = store.update { it.copy(tasbih = edit(it.tasbih)) }

    val low = isLow()
    val top = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier.fillMaxWidth().height(72.dp).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RoundButton(R.drawable.ic_chevron_right, "رجوع", nav::back)
                Heading("المسبحة", Modifier.weight(1f), 22.sp)
                NightButton()
                SettingsButton()
            }
            Switcher(kinds, tasbih.kind, { kind -> change { it.copy(kind = kind, count = 0) } }, Modifier.padding(horizontal = 18.dp).widthIn(max = CONTENT_WIDTH))
        }
    }
    val beads = @Composable { modifier: Modifier ->
        BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
            val size = minOf(maxWidth - 40.dp, maxHeight - 24.dp, 420.dp).coerceAtLeast(96.dp)
            Beads(tasbih, size) {
                before = 0
                change(Tasbih::next)
                if (tasbih.vibrate) {
                    haptic.performHapticFeedback(if (tasbih.count + 1 == ROUND) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }
    val totals = @Composable { modifier: Modifier ->
        Column(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("مجموع اليوم", size = 14.sp, color = palette.muted)
                    Text("${tasbih.today}", size = 26.sp, weight = FontWeight.SemiBold, lineHeight = 1.25.em)
                }
                RoundButton(
                    R.drawable.ic_undo, if (before > 0) "أعد العدد $before" else "تراجع عن آخر تسبيحة",
                    {
                        if (before > 0) {
                            val back = before
                            change { it.copy(count = back) }
                            before = 0
                        } else {
                            change { it.copy(count = it.count - 1, today = (it.today - 1).coerceAtLeast(0)) }
                        }
                    },
                    background = palette.card, color = palette.accent, shape = RoundedCornerShape(12.dp), enabled = tasbih.count > 0 || before > 0,
                )
                SoftButton("ابدأ من جديد", {
                    val old = tasbih.count
                    change { it.copy(count = 0) }
                    before = old
                }, enabled = tasbih.count > 0)
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("اهتزاز مع كل تسبيحة", Modifier.weight(1f), 16.sp)
                Switch(tasbih.vibrate, "اهتزاز مع كل تسبيحة") { on -> change { it.copy(vibrate = on) } }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(palette.sky)) {
        Box(Modifier.fillMaxSize().girih())
        if (low) {
            // The beads keep their size beside the words when the phone lies on its side.
            Row(Modifier.fillMaxSize().safeDrawingPadding(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    top(Modifier.fillMaxWidth())
                    totals(Modifier.fillMaxWidth().padding(14.dp).clip(RoundedCornerShape(16.dp)).background(palette.ground).padding(16.dp))
                }
                beads(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                top(Modifier.fillMaxWidth().statusBarsPadding())
                beads(Modifier.weight(1f).fillMaxWidth())
                totals(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(palette.ground).navigationBarsPadding()
                        .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun Beads(tasbih: Tasbih, size: androidx.compose.ui.unit.Dp, onTap: () -> Unit) {
    val gold = palette.gold
    val rest = palette.line
    Box(
        Modifier.size(size).clickable(remember { MutableInteractionSource() }, null, onClick = onTap).semantics {
            contentDescription = "سبّح"
            stateDescription = "${tasbih.count} من $ROUND"
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val unit = this.size.minDimension / 340f
            for (i in 0 until ROUND) {
                // Beads move to the right hand side first, like a string pulled through the fingers.
                val angle = -PI / 2 + i * 2 * PI / ROUND
                val at = Offset(center.x + (151 * unit * cos(angle)).toFloat(), center.y + (151 * unit * sin(angle)).toFloat())
                drawCircle(if (i < tasbih.count) gold else rest, (if (i == tasbih.count - 1) 13 else 10) * unit, at)
            }
        }
        val scale = size.value / 340f
        Column(
            Modifier.size(260.dp * scale).background(palette.ground, CircleShape),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
        ) {
            // The circle has a fixed size, so its text follows the circle and not the text size of the phone.
            val density = LocalDensity.current
            fun fixed(points: Int) = with(density) { (points * scale).dp.toSp() }
            Text(words[tasbih.kind], size = fixed(28), family = Naskh, lineHeight = 1.8.em, maxLines = 1)
            Text("${tasbih.count}", size = fixed(96), weight = FontWeight.Light, lineHeight = 1.1.em, maxLines = 1)
            Text("من $ROUND", size = fixed(16), maxLines = 1)
        }
    }
}
