package com.zadalmuslim.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Mercator
import com.zadalmuslim.app.data.Mosque
import com.zadalmuslim.app.data.StreetMap
import com.zadalmuslim.app.data.TileId
import com.zadalmuslim.core.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

private const val SQUARE = 256
private const val EQUATOR = 40_075_016.686

/** What part of the world a map shows. */
@Stable
class MapState(x: Double, y: Double, zoom: Float) {
    var x by mutableDoubleStateOf(x)
        private set
    var y by mutableDoubleStateOf(y)
        private set
    var zoom by mutableFloatStateOf(zoom)
        private set
    internal var size by mutableStateOf(IntSize.Zero)
    internal var density = 1f

    val centre: Place get() = Mercator.place(x, y)

    /** Pixels of the whole world. */
    private val world: Double get() = SQUARE * density * 2.0.pow(zoom.toDouble())

    fun toScreen(place: Place) = toScreen(Mercator.x(place), Mercator.y(place))

    internal fun toScreen(x: Double, y: Double) = Offset(((x - this.x) * world + size.width / 2f).toFloat(), ((y - this.y) * world + size.height / 2f).toFloat())

    fun pixelsPerMetre(): Float = (world / (EQUATOR * cos(Math.toRadians(centre.latitude)))).toFloat()

    internal fun move(pan: Offset, by: Float, around: Offset) {
        val before = zoom
        zoom = (zoom + ln(by) / ln(2f)).coerceIn(WIDEST, CLOSEST)
        val grown = 2.0.pow((zoom - before).toDouble())
        // The point between the fingers stays between the fingers.
        x += ((around.x - size.width / 2f) * (grown - 1) - pan.x) / world
        y += ((around.y - size.height / 2f) * (grown - 1) - pan.y) / world
        x = (x + 1) % 1
        y = y.coerceIn(0.05, 0.95)
    }

    suspend fun flyTo(place: Place, zoomTo: Float = zoom) {
        val fromX = x
        val fromY = y
        val fromZoom = zoom
        val toX = Mercator.x(place)
        val toY = Mercator.y(place)
        val to = zoomTo.coerceIn(WIDEST, CLOSEST)
        Animatable(0f).animateTo(1f, tween(450)) {
            x = fromX + (toX - fromX) * value
            y = fromY + (toY - fromY) * value
            zoom = fromZoom + (to - fromZoom) * value
        }
    }

    suspend fun zoomBy(steps: Float) = flyTo(centre, zoom + steps)

    fun jump(place: Place, to: Float) {
        x = Mercator.x(place)
        y = Mercator.y(place)
        zoom = to.coerceIn(WIDEST, CLOSEST)
    }

    /** How close the map must be for [metres] to fit between the middle and the edge. */
    fun zoomFor(metres: Double, latitude: Double): Float {
        val half = (minOf(size.width, size.height) / density / 2f - 40f).coerceAtLeast(80f)
        return (ln(half * EQUATOR * cos(Math.toRadians(latitude)) / (SQUARE * metres.coerceAtLeast(50.0))) / ln(2.0)).toFloat()
    }

    companion object {
        const val WIDEST = 9f
        const val CLOSEST = 18.5f
        val saver = Saver<MapState, List<Double>>({ listOf(it.x, it.y, it.zoom.toDouble()) }, { MapState(it[0], it[1], it[2].toFloat()) })
    }
}

@Composable
fun rememberMapState(start: Place, zoom: Float = 14.5f): MapState =
    rememberSaveable(saver = MapState.saver) { MapState(Mercator.x(start), Mercator.y(start), zoom) }

/** Turns the shapes of [StreetMap] into pictures, once for each square, so that moving the map stays smooth. */
private class Painter(private val streets: StreetMap, private val dark: Boolean, private val density: Float) {
    private val side = (SQUARE * density).roundToInt()
    private val pictures = object : LruCache<TileId, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: TileId, value: Bitmap) = value.byteCount
    }

    /** Names of districts by the square they came from, with their place on the map of the world. */
    val names = HashMap<TileId, List<Pair<StreetMap.Drawing.Name, Offset64>>>()

    fun ready(id: TileId): Bitmap? = pictures.get(id)

    suspend fun make(id: TileId): Boolean {
        if (pictures.get(id) != null) return true
        val depth = (id.zoom - 1).coerceIn(0, StreetMap.DEEPEST)
        val step = id.zoom - depth
        val from = TileId(depth, id.x shr step, id.y shr step)
        val drawing = streets.tile(from) ?: return false
        names.getOrPut(from) {
            val count = (1 shl depth).toDouble()
            drawing.names.map { it to Offset64((from.x + it.x) / count, (from.y + it.y) / count) }
        }
        withContext(Dispatchers.Default) {
            val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            canvas.drawColor(ground(dark).toArgb())
            val whole = side * (1 shl step).toFloat()
            canvas.translate(-(id.x - ((id.x shr step) shl step)) * side.toFloat(), -(id.y - ((id.y shr step) shl step)) * side.toFloat())
            val scale = whole / StreetMap.Drawing.SIDE
            canvas.scale(scale, scale)
            val latitude = Mercator.place(0.0, (id.y + 0.5) / (1 shl id.zoom)).latitude
            val pixelsPerMetre = side * (1 shl id.zoom) / (EQUATOR * cos(Math.toRadians(latitude)))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (shape in drawing.shapes.sortedBy { it.style }) {
                val style = shape.style
                if (style == StreetMap.Style.PATH && id.zoom < 16) continue
                paint.color = color(style, dark).toArgb()
                if (style.width == 0f) {
                    paint.style = Paint.Style.FILL
                } else {
                    paint.style = Paint.Style.STROKE
                    val thinnest = (style.ordinal - 2) * 0.45f * density
                    paint.strokeWidth = max((style.width * pixelsPerMetre).toFloat(), thinnest) / scale
                }
                canvas.drawPath(shape.path, paint)
            }
            pictures.put(id, picture)
        }
        return true
    }

    companion object {
        fun ground(dark: Boolean) = if (dark) Color(0xFF10282A) else Color(0xFFECE6DA)

        fun color(style: StreetMap.Style, dark: Boolean) = when (style) {
            StreetMap.Style.GREEN -> if (dark) Color(0xFF16372F) else Color(0xFFD9E3CF)
            StreetMap.Style.WATER -> if (dark) Color(0xFF0A3540) else Color(0xFFCFE0E3)
            StreetMap.Style.BUILDING -> if (dark) Color(0xFF1A3638) else Color(0xFFE0D8C7)
            StreetMap.Style.PATH -> if (dark) Color(0xFF213F41) else Color(0xFFFAF8F3)
            else -> if (dark) Color(0xFF2C4C4E) else Color.White
        }
    }
}

private class Offset64(val x: Double, val y: Double)

/** What a pin says, and whether it is the chosen one. */
class Pin(val mosque: Mosque, val label: String)

/**
 * A map in the colours of the app: streets, the user, and mosques. Pins that would cover each
 * other become dots. Without streets it still shows which way and how far everything is.
 */
@Composable
fun MapView(
    state: MapState,
    pins: List<Pin>,
    chosen: Mosque?,
    here: Place?,
    accuracy: Float,
    retry: Int,
    modifier: Modifier = Modifier,
    onStreets: (Boolean) -> Unit = {},
    onTouched: () -> Unit = {},
    onChoose: (Mosque) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val colors = palette
    val painter = remember(colors.dark, density) { Painter(StreetMap.get(context), colors.dark, density) }
    // Read while drawing, so that a square that arrives is painted.
    var arrived by remember { mutableIntStateOf(0) }
    var streets by remember { mutableStateOf(true) }
    val said by rememberUpdatedState(onStreets)
    val choose by rememberUpdatedState(onChoose)
    val touched by rememberUpdatedState(onTouched)
    val shown by rememberUpdatedState(pins)
    val text = rememberTextMeasurer(64)
    val mosque = painterResource(R.drawable.ic_mosque)
    state.density = density

    LaunchedEffect(painter, retry) {
        snapshotFlow { visible(state) }.collectLatest { wanted ->
            var missed = 0
            kotlinx.coroutines.coroutineScope {
                for (id in wanted) launch { if (painter.make(id)) arrived++ else missed++ }
            }
            if (wanted.isNotEmpty()) {
                streets = missed < wanted.size
                said(streets)
            }
        }
    }

    Box(
        modifier.clipToBounds().onSizeChanged { state.size = it }
            .pointerInput(state) {
                detectTransformGestures { centre, pan, zoom, _ ->
                    touched()
                    state.move(pan, zoom, centre)
                }
            }
            .pointerInput(state) {
                detectTapGestures(onDoubleTap = { state.move(Offset.Zero, 2f, it) }) { at ->
                    val nearest = shown.minByOrNull { (state.toScreen(it.mosque.place) - at).getDistance() } ?: return@detectTapGestures
                    if ((state.toScreen(nearest.mosque.place) - at).getDistance() < 44.dp.toPx()) choose(nearest.mosque)
                }
            }
            .drawBehind {
                drawRect(Painter.ground(colors.dark))
                if (arrived >= 0) squares(state, painter)
                if (here != null) {
                    if (!streets) rings(state, here, colors, text)
                    user(state, here, accuracy)
                }
                val taken = ArrayList<Rect>()
                val dots = ArrayList<Offset>()
                val order = pins.sortedByDescending { it.mosque == chosen }
                val area = Rect(Offset.Zero, size).inflate(30.dp.toPx())
                val chips = ArrayList<Triple<Pin, Rect, androidx.compose.ui.text.TextLayoutResult>>()
                for (pin in order) {
                    val at = state.toScreen(pin.mosque.place)
                    if (at !in area) continue
                    if (chips.size >= 40) {
                        dots += at
                        continue
                    }
                    val label = text.measure(pin.label, TextStyle(color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, fontFamily = Plex), softWrap = false, maxLines = 1)
                    val wide = label.size.width + 42.dp.toPx()
                    val box = Rect(Offset(at.x - wide / 2, at.y - 44.dp.toPx()), Size(wide, 38.dp.toPx()))
                    if (taken.any { it.overlaps(box.inflate(3.dp.toPx())) }) {
                        dots += at
                    } else {
                        taken += box
                        chips += Triple(pin, box, label)
                    }
                }
                for (at in dots) {
                    drawCircle(Color.White, 6.dp.toPx(), at)
                    drawCircle(colors.button, 4.5.dp.toPx(), at)
                }
                if (arrived >= 0) districts(state, painter, colors, text, taken)
                // The chosen one last, on top of all.
                for ((pin, box, label) in chips.reversed()) {
                    val on = pin.mosque == chosen
                    val ink = if (on) Color(0xFF241402) else Color.White
                    val round = CornerRadius(11.dp.toPx())
                    val tip = Offset(box.center.x, box.bottom + 6.dp.toPx())
                    val fill = if (on) Color(0xFFC79B45) else colors.button
                    drawPath(tail(tip, 8.dp.toPx(), 8.dp.toPx()), Color.White)
                    drawRoundRect(Color.White, box.topLeft, box.size, round)
                    val inner = box.deflate(2.dp.toPx())
                    drawPath(tail(tip - Offset(0f, 3.dp.toPx()), 6.dp.toPx(), 6.dp.toPx()), fill)
                    drawRoundRect(fill, inner.topLeft, inner.size, CornerRadius(9.dp.toPx()))
                    val icon = 19.dp.toPx()
                    translate(box.right - 9.dp.toPx() - icon, box.center.y - icon / 2) {
                        with(mosque) { draw(Size(icon, icon), colorFilter = ColorFilter.tint(ink)) }
                    }
                    drawText(label, ink, Offset(box.left + 10.dp.toPx(), box.center.y - label.size.height / 2f))
                }
            },
    )
}

private fun tail(tip: Offset, half: Float, height: Float) = androidx.compose.ui.graphics.Path().apply {
    moveTo(tip.x - half, tip.y - height)
    lineTo(tip.x + half, tip.y - height)
    lineTo(tip.x, tip.y)
    close()
}

private fun visible(state: MapState): List<TileId> {
    if (state.size.width == 0) return emptyList()
    val zoom = state.zoom.roundToInt().coerceAtMost(18)
    val count = 1 shl zoom
    val side = SQUARE * state.density * 2.0.pow((state.zoom - zoom).toDouble())
    val halfX = state.size.width / side / 2
    val halfY = state.size.height / side / 2
    val all = ArrayList<TileId>()
    for (y in floor(state.y * count - halfY).toInt()..floor(state.y * count + halfY).toInt()) {
        if (y !in 0 until count) continue
        for (x in floor(state.x * count - halfX).toInt()..floor(state.x * count + halfX).toInt()) all += TileId(zoom, Math.floorMod(x, count), y)
    }
    return all
}

private fun DrawScope.squares(state: MapState, painter: Painter) {
    for (id in visible(state)) {
        val count = 1 shl id.zoom
        val side = SQUARE * state.density * 2.0.pow((state.zoom - id.zoom).toDouble())
        var dx = id.x - state.x * count
        // Across the line where the days change.
        if (dx > count / 2) dx -= count else if (dx < -count / 2) dx += count
        val left = (dx * side + size.width / 2).toFloat()
        val top = ((id.y - state.y * count) * side + size.height / 2).toFloat()
        val to = IntOffset(floor(left).toInt(), floor(top).toInt())
        val toSize = IntSize((left + side.toFloat()).roundToInt() + 1 - to.x, (top + side.toFloat()).roundToInt() + 1 - to.y)
        // Until the sharp picture is there, a part of a wider one stands in.
        for (up in 0..5) {
            val picture = painter.ready(TileId(id.zoom - up, id.x shr up, id.y shr up)) ?: continue
            val part = picture.width shr up
            if (part == 0) break
            val from = IntOffset((id.x - ((id.x shr up) shl up)) * part, (id.y - ((id.y shr up) shl up)) * part)
            drawImage(picture.asImageBitmap(), from, IntSize(part, part), to, toSize)
            break
        }
    }
}

/** Where there is room between the pins, most important first. */
private fun DrawScope.districts(state: MapState, painter: Painter, colors: Palette, text: androidx.compose.ui.text.TextMeasurer, taken: List<Rect>) {
    val depth = (state.zoom.roundToInt().coerceAtMost(18) - 1).coerceIn(0, StreetMap.DEEPEST)
    val all = taken.toMutableList()
    val area = Rect(Offset.Zero, size)
    painter.names.filterKeys { it.zoom == depth }.values.flatten().distinctBy { it.first.text }.sortedBy { it.first.rank }
        .map { (name, world) -> name to state.toScreen(world.x, world.y) }.filter { it.second in area }.take(12)
        .forEach { (name, at) ->
            val label = text.measure(name.text, TextStyle(color = colors.muted, fontSize = 13.sp, fontWeight = FontWeight.Medium, fontFamily = Plex), softWrap = false, maxLines = 1)
            val box = Rect(at - Offset(label.size.width / 2f, label.size.height / 2f), Size(label.size.width.toFloat(), label.size.height.toFloat()))
            if (all.none { it.overlaps(box) }) {
                all += box
                drawText(label, topLeft = box.topLeft)
            }
        }
}

private fun DrawScope.user(state: MapState, here: Place, accuracy: Float) {
    val at = state.toScreen(here)
    val blue = Color(0xFF2F6FC4)
    val reach = (accuracy * state.pixelsPerMetre()).coerceIn(26.dp.toPx(), size.maxDimension)
    drawCircle(blue.copy(alpha = 0.16f), reach, at)
    drawCircle(Color.White, 12.dp.toPx(), at)
    drawCircle(blue, 8.5.dp.toPx(), at)
}

/** Circles of round distances, for when there are no streets to judge by. */
private fun DrawScope.rings(state: MapState, here: Place, colors: Palette, text: androidx.compose.ui.text.TextMeasurer) {
    val at = state.toScreen(here)
    val perMetre = state.pixelsPerMetre()
    val step = listOf(100, 250, 500, 1000, 2500, 5000, 10_000, 25_000).firstOrNull { it * perMetre > 70.dp.toPx() } ?: return
    val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
    for (i in 1..4) {
        val radius = step * i * perMetre
        drawCircle(colors.pattern, radius, at, style = Stroke(1.dp.toPx(), pathEffect = dash))
        val label = text.measure(metres(step * i), TextStyle(color = colors.muted, fontSize = 12.sp, fontFamily = Plex), softWrap = false, maxLines = 1)
        drawText(label, topLeft = Offset(at.x - label.size.width / 2f, at.y - radius - label.size.height))
    }
}

/** "190 م" or "1.2 كم". */
internal fun metres(n: Int): String = when {
    n < 1000 -> "${(n / 10f).roundToInt().coerceAtLeast(1) * 10}\u00a0م"
    n < 10_000 && n % 1000 >= 50 -> "%.1f كم".format(java.util.Locale.US, n / 1000f)
    else -> "${(n / 1000f).roundToInt()} كم"
}
