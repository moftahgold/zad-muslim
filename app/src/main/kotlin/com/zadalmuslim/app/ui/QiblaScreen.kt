package com.zadalmuslim.app.ui

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Compass
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.core.Qibla
import kotlin.math.abs
import kotlin.math.roundToInt

/** How close is close enough: a compass in a phone is not better than this. */
private const val AIM = 4
private val directions = listOf("شمال", "شرق", "جنوب", "غرب")

/** "Turn right 36 degrees", for a turn as [Qibla.turn] gives it. */
internal fun turnWords(turn: Int): String = if (turn > 0) "يمينًا" else "يسارًا"

@Composable
fun QiblaScreen(settings: Settings, preview: Float? = null) {
    val context = LocalContext.current
    val place = settings.home.place
    val bearing = remember(place) { Qibla.bearing(place) }
    val hasCompass = remember { preview != null || Compass.exists(context) }
    var bySun by rememberSaveable { mutableStateOf(!hasCompass) }
    var heading by remember { mutableFloatStateOf(preview ?: Float.NaN) }
    var trusted by remember { mutableStateOf(true) }

    if (!bySun && preview == null) {
        LifecycleResumeEffect(place) {
            val compass = Compass(context.activityOrSelf(), place) { angle, good ->
                heading = angle
                trusted = good
            }
            if (!compass.start()) bySun = true
            onPauseOrDispose { compass.stop() }
        }
    }

    val sun = if (bySun) Qibla.sunBearing(rememberNow(30_000), place) else null
    // Worked out again only when it moves by a whole degree.
    val turn by remember(bearing, bySun, sun) {
        derivedStateOf {
            when {
                bySun -> Qibla.turn(sun ?: 0.0, bearing).roundToInt()
                heading.isNaN() -> null
                else -> Qibla.turn(heading.toDouble(), bearing).roundToInt()
            }
        }
    }
    val there = !bySun && turn?.let { abs(it) <= AIM } == true
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(there) { if (there) haptic.performHapticFeedback(HapticFeedbackType.LongPress) }

    // A phone on its side shows the words beside the dial, so that both are seen at once.
    val low = isLow()
    val words = @Composable { modifier: Modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            val now = turn
            val words = when {
                now == null -> "نقرأ البوصلة"
                there -> "أنت باتجاه القبلة"
                abs(now) <= AIM -> if (sun != null) "القبلة باتجاه الشمس" else "القبلة باتجاه الشمال"
                else -> "استدر ${turnWords(now)} ${abs(now)}°"
            }
            // Read out in steps, or a screen reader would never stop talking while the phone turns.
            val spoken = if (now == null || abs(now) <= AIM) words else "استدر ${turnWords(now)} نحو ${(abs(now) / 15f).roundToInt().coerceAtLeast(1) * 15} درجة"
            Text(
                words, Modifier.clearAndSetSemantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
                33.sp, FontWeight.Medium, align = TextAlign.Center, lineHeight = 1.35.em,
            )
            Text(
                "القبلة ${bearing.roundToInt()}° من الشمال، ومكة على بعد ${"%,d".format(java.util.Locale.US, Qibla.distanceKm(place).roundToInt())}\u00a0كم",
                Modifier.fillMaxWidth(), 14.sp, align = TextAlign.Center,
            )
        }
    }
    Page("القبلة", null, if (low) 92.dp else 208.dp, bottomBar = true, hero = {
        if (!low) words(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 76.dp, bottom = 16.dp))
    }) {
        section("dial") {
            if (low) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Column(Modifier.weight(1f)) {
                        if (bySun) SunPicture(turn ?: 0, sun != null) else Dial(bearing.toFloat(), there) { if (heading.isNaN()) 0f else heading }
                    }
                    Column(Modifier.weight(1f)) {
                        words(Modifier.fillMaxWidth().padding(bottom = 14.dp))
                        if (bySun) SunWords(turn ?: 0, sun != null, if (hasCompass) ({ bySun = false }) else null) else Calibrate(trusted) { bySun = true }
                    }
                }
            } else if (bySun) {
                SunPicture(turn ?: 0, sun != null)
                SunWords(turn ?: 0, sun != null, if (hasCompass) ({ bySun = false }) else null)
            } else {
                Dial(bearing.toFloat(), there) { if (heading.isNaN()) 0f else heading }
                Calibrate(trusted) { bySun = true }
            }
        }
    }
}

@Composable
private fun ColumnScope.Dial(bearing: Float, there: Boolean, heading: () -> Float) {
    val colors = palette
    val text = rememberTextMeasurer()
    val mark by animateColorAsState(if (there) colors.accent else colors.amber, label = "mark")
    val rim = if (there) colors.accent else colors.line
    BoxWithConstraints(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp, bottom = 12.dp), contentAlignment = Alignment.TopCenter) {
        // Never higher than what one sees at once on a small phone.
        val window = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val side = minOf(maxWidth, 440.dp, if (isLow()) window * 0.44f else (window * 0.5f).coerceAtLeast(220.dp))
        Box(Modifier.padding(top = 26.dp).size(side)) {
            Canvas(Modifier.fillMaxSize()) {
                val unit = size.width / 330
                drawCircle(colors.card, 163 * unit)
                drawCircle(rim, 163 * unit, style = Stroke((if (there) 6f else 1.5f) * unit))
            }
            // Drawn once. Turning the phone only turns the layer.
            Canvas(
                Modifier.fillMaxSize().graphicsLayer { rotationZ = -heading() }
                    .clearAndSetSemantics { contentDescription = "بوصلة القبلة" },
            ) { dial(colors, text, bearing) }
        }
        Canvas(Modifier.size(24.dp, 20.dp)) {
            drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }, mark)
        }
    }
}

private fun DrawScope.dial(colors: Palette, text: TextMeasurer, bearing: Float) {
    val unit = size.width / 330
    for (angle in 0 until 360 step 5) rotate(angle.toFloat()) {
        val big = angle % 30 == 0
        drawLine(
            colors.muted.copy(alpha = if (big) 0.9f else 0.45f), Offset(center.x, 14 * unit), Offset(center.x, (if (big) 27 else 21) * unit),
            (if (big) 2.4f else 1.5f) * unit, StrokeCap.Round,
        )
    }
    directions.forEachIndexed { i, name ->
        val drawn = text.measure(
            name,
            TextStyle(if (i == 0) colors.amber else colors.ink, (16 * unit).toSp(), FontWeight.SemiBold, fontFamily = Plex),
        )
        rotate(i * 90f) { drawText(drawn, topLeft = Offset(center.x - drawn.size.width / 2f, 44 * unit - drawn.size.height / 2f)) }
    }
    drawCircle(colors.tint, 92 * unit)
    rotate(bearing) {
        fun side(x: Float, y: Float, color: Color) = drawPath(
            androidx.compose.ui.graphics.Path().apply {
                moveTo(center.x, y * unit); lineTo(center.x + x * unit, center.y); lineTo(center.x, center.y); close()
            },
            color,
        )
        side(-19f, 74f, Color(0xFFB58A35))
        side(19f, 74f, Color(0xFFA9661F))
        val tail = colors.dome.copy(alpha = 0.45f)
        side(-19f, 256f, tail)
        side(19f, 256f, tail)
        kaaba(Offset(center.x, 40 * unit), unit)
    }
    drawCircle(colors.ground, 12 * unit)
    drawCircle(colors.button, 12 * unit, style = Stroke(5 * unit))
}

private fun DrawScope.kaaba(at: Offset, unit: Float) = translate(at.x, at.y) {
    val gold = Color(0xFFE9BE66)
    val corner = Offset(-19 * unit, -19 * unit)
    val side = Size(38 * unit, 38 * unit)
    drawRoundRect(Color(0xFF15201C), corner, side, CornerRadius(7 * unit))
    drawRoundRect(gold, corner, side, CornerRadius(7 * unit), Stroke(1.5f * unit))
    drawLine(gold, Offset(-19 * unit, -8 * unit), Offset(19 * unit, -8 * unit), 4 * unit)
    drawRect(gold, Offset(3 * unit, 3 * unit), Size(8 * unit, 16 * unit))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Calibrate(trusted: Boolean, onSun: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open || !trusted) {
        Text(
            if (trusted) {
                "حرّك هاتفك على شكل الرقم 8 ثلاث مرات، بعيدًا عن المعادن والمغناطيس."
            } else {
                "البوصلة غير دقيقة الآن. ابتعد عن المعادن وغطاء الهاتف المغناطيسي، وحرّك هاتفك على شكل الرقم 8 ثلاث مرات."
            },
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp), align = TextAlign.Center,
        )
    }
    FlowRow(
        Modifier.align(Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp),
    ) {
        if (trusted) SoftButton(if (open) "تم" else "عاير البوصلة", { open = !open }, size = 14.sp)
        SoftButton("هاتفي بلا بوصلة", onSun, size = 14.sp)
    }
}

/** For phones with no compass: the sun by day and the pole star by night show where to start turning from. */
@Composable
private fun ColumnScope.SunPicture(turn: Int, day: Boolean) {
    val colors = palette
    val star = painterResource(if (day) R.drawable.ic_sun else R.drawable.ic_star)
    val kaaba = painterResource(R.drawable.ic_kaaba)
    val near = abs(turn) <= AIM
    Canvas(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(if (isLow()) 200.dp else 292.dp).clearAndSetSemantics {}) {
        val unit = size.width / 292
        val top = center.y - 106 * unit
        drawCircle(colors.card, 106 * unit)
        drawLine(
            colors.amber, center, Offset(center.x, top + 12 * unit), 3 * unit, StrokeCap.Round,
            PathEffect.dashPathEffect(floatArrayOf(2 * unit, 8 * unit)),
        )
        drawArc(
            colors.accent, -90f, turn.toFloat(), false, Offset(center.x - 56 * unit, center.y - 56 * unit), Size(112 * unit, 112 * unit),
            style = Stroke(4 * unit, cap = StrokeCap.Round),
        )
        rotate(turn.toFloat()) { drawLine(colors.accent, center, Offset(center.x, top + 16 * unit), 5 * unit, StrokeCap.Round) }
        // Close together they would hide each other, and then the sun is the one to look for.
        if (!near) {
            val angle = Math.toRadians(turn.toDouble())
            badge(center + Offset((106 * unit * kotlin.math.sin(angle)).toFloat(), (-106 * unit * kotlin.math.cos(angle)).toFloat()), kaaba, colors.button, Color.White, colors.ground, unit)
        }
        badge(Offset(center.x, top), star, Color(0xFFFFC56B), Color(0xFF4A2A00), colors.ground, unit)
        drawCircle(colors.accent, 13 * unit)
        drawCircle(colors.ground, 13 * unit, style = Stroke(5 * unit))
    }
}

@Composable
private fun ColumnScope.SunWords(turn: Int, day: Boolean, onCompass: (() -> Unit)?) {
    val near = abs(turn) <= AIM
    val from = if (day) "الشمس" else "نجم الشمال"
    val then = if (near) "فأنت باتجاه القبلة." else "ثم استدر ${turnWords(turn)} ${abs(turn)} درجة."
    Text(
        (if (day) "" else "الشمس غائبة. ") + "قف ووجهك إلى $from، $then" + if (day) " لا تحدّق في الشمس." else "",
        Modifier.align(Alignment.CenterHorizontally).padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp), 16.sp, align = TextAlign.Center, lineHeight = 1.75.em,
    )
    if (onCompass != null) SoftButton("ارجع إلى البوصلة", onCompass, Modifier.align(Alignment.CenterHorizontally), size = 14.sp)
}

private fun DrawScope.badge(at: Offset, picture: Painter, ground: Color, ink: Color, edge: Color, unit: Float) {
    drawCircle(ground, 27 * unit, at)
    drawCircle(edge, 27 * unit, at, style = Stroke(5 * unit))
    translate(at.x - 13 * unit, at.y - 13 * unit) {
        with(picture) { draw(Size(26 * unit, 26 * unit), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(ink)) }
    }
}

/** The compass has to know how the screen is turned, which only an activity can tell. */
private fun Context.activityOrSelf(): Context {
    var context = this
    while (context is android.content.ContextWrapper) {
        if (context is android.app.Activity) return context
        context = context.baseContext
    }
    return this
}
