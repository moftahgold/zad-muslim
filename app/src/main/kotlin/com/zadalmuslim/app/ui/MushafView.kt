package com.zadalmuslim.app.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import com.zadalmuslim.app.data.AyahBox
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zadalmuslim.app.data.MushafLook
import com.zadalmuslim.app.data.MushafPage
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.MushafPainter
import com.zadalmuslim.app.data.PageAyah
import com.zadalmuslim.app.data.Shelf
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.data.Trouble
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the page lies on the screen: how large, how far it is moved, and how far it is turned.
 *
 * The next page waits at the left and below, as in an Arabic book, so a finger can turn in all four
 * directions. A page that is larger than the screen moves first, and turns from its edge.
 */
@Stable
class MushafState(private val scope: CoroutineScope, start: Int) {
    var page by mutableStateOf(start)
        private set
    var view by mutableStateOf(Size.Zero)

    /** 1 is the whole page, or its whole width where the screen is low. */
    var zoom by mutableFloatStateOf(1f)
        private set
    var pan by mutableStateOf(Offset.Zero)
        private set

    /** How far the turning page is from its place, on one of the two axes. */
    var turn by mutableFloatStateOf(0f)
        private set
    var turnsAcross by mutableStateOf(true)
        private set
    var moving by mutableStateOf(false)

    /** The verse that a search led to, as its surah and number. It stays lit until the page is touched. */
    var lit by mutableStateOf<Pair<Int, Int>?>(null)

    /** Why the page cannot be shown now. */
    var trouble by mutableStateOf<Trouble?>(null)

    /** Whether the page has been drawn. */
    var isShown by mutableStateOf(false)
    private var attempt by mutableIntStateOf(0)
    private var job: Job? = null

    /** What a turn that is under way ends with, so that a new touch can bring it to its end at once. */
    private var ending: (() -> Unit)? = null

    val base: Float
        get() {
            if (view == Size.Zero) return 1f
            val across = view.width / MushafPage.WIDTH
            val down = view.height / MushafPage.HEIGHT
            // On its side, a phone shows the page by its width and scrolls, as whole it could not be read.
            return if (across > down * 1.25f) minOf(across, down * 2.4f) else minOf(across, down)
        }
    val scale: Float get() = base * zoom
    private val size: Size get() = Size(MushafPage.WIDTH * scale, MushafPage.HEIGHT * scale)

    /** The corner of the page on the screen. */
    val corner: Offset get() = Offset((view.width - size.width) / 2 + pan.x, (view.height - size.height) / 2 + pan.y)

    private fun room(): Offset = Offset(((size.width - view.width) / 2).coerceAtLeast(0f), ((size.height - view.height) / 2).coerceAtLeast(0f))

    private fun held(to: Offset): Offset = room().let { Offset(to.x.coerceIn(-it.x, it.x), to.y.coerceIn(-it.y, it.y)) }

    fun moveBy(by: Offset) {
        pan = held(pan + by)
    }

    fun zoomBy(factor: Float, around: Offset) {
        val old = scale
        zoom = (zoom * factor).coerceIn(1f, MOST)
        val from = Offset(around.x - view.width / 2 - pan.x, around.y - view.height / 2 - pan.y)
        pan = held(pan - from * (scale / old - 1f))
    }

    fun zoomTo(target: Float, around: Offset = Offset(view.width / 2, view.height / 2)) {
        job?.cancel()
        job = scope.launch {
            moving = true
            try {
                animate(zoom, target.coerceIn(1f, MOST), animationSpec = tween(220)) { value, _ -> zoomBy(value / zoom, around) }
            } finally {
                moving = false
            }
        }
    }

    /** Whether the page still has something to show in the direction the finger pulls it. */
    fun canMove(by: Offset, across: Boolean): Boolean {
        val room = room()
        return if (across) {
            if (by.x > 0) pan.x < room.x - 1 else pan.x > -room.x + 1
        } else {
            if (by.y > 0) pan.y < room.y - 1 else pan.y > -room.y + 1
        }
    }

    /** One page on for a pull to the right or up, one back for a pull to the left or down. */
    private fun step(offset: Float, across: Boolean): Int = if (offset == 0f) 0 else if (across == offset > 0) 1 else -1

    fun hasPage(step: Int) = page + step in 1..Surahs.PAGES

    fun drag(by: Float, across: Boolean) {
        turnsAcross = across
        // Before the first page and after the last there is nothing, so the page gives way only a little.
        turn += if (hasPage(step(turn + by, across))) by else by * 0.25f
    }

    fun release(speed: Float, across: Boolean, density: Float) {
        val at = turn
        val length = if (across) view.width else view.height
        val step = step(at, across)
        val far = abs(at) > length * 0.18f || abs(speed) > 500 * density && speed > 0 == at > 0 && abs(at) > 24 * density
        if (far && step != 0 && hasPage(step)) finish(step, across, if (at > 0) length else -length) else settle()
    }

    fun settle() {
        job = scope.launch { turnTo(0f) }
    }

    private fun finish(step: Int, across: Boolean, end: Float) {
        val target = page + step
        turnsAcross = across
        ending = { show(target) }
        job = scope.launch {
            turnTo(end)
            finishNow()
        }
    }

    private suspend fun turnTo(end: Float) = animate(turn, end, animationSpec = tween(250)) { value, _ -> turn = value }

    private fun finishNow() {
        ending?.invoke()
        ending = null
    }

    /** Turns with the same motion as a finger, for the buttons and taps. */
    fun turnBy(step: Int, across: Boolean = true) {
        stop()
        if (!hasPage(step)) return
        val length = if (across) view.width else view.height
        finish(step, across, if (across == step > 0) length else -length)
    }

    fun goTo(number: Int, verse: Pair<Int, Int>? = null) {
        stop()
        lit = verse
        zoom = 1f
        show(number.coerceIn(1, Surahs.PAGES))
    }

    private fun show(number: Int) {
        page = number.coerceIn(1, Surahs.PAGES)
        // A page that is larger than the screen begins at its top right corner.
        pan = room()
        pan = Offset(-pan.x, pan.y)
        turn = 0f
    }

    /** Brings a height of the page, in points, to the middle of the screen as far as the page allows. */
    fun lookAt(height: Float) {
        pan = held(Offset(pan.x, size.height / 2 - height * scale))
    }

    /** Ends a motion that is still going on, as the finger is on the page again. */
    fun stop() {
        job?.cancel()
        job = null
        finishNow()
    }

    fun fling(speed: Offset) {
        if (zoom == 1f && room() == Offset.Zero) return
        job = scope.launch {
            var last = Offset.Zero
            Animatable(Offset.Zero, Offset.VectorConverter).animateDecay(speed, exponentialDecay(1.6f)) {
                moveBy(value - last)
                last = value
            }
        }
    }

    /** Asks once more for a page that could not be fetched. */
    fun tryAgain() {
        trouble = null
        attempt++
    }

    /** The same, without a word about it. */
    internal fun tryQuietly() {
        attempt++
    }

    /** What the pages on the screen depend on, apart from their look and size. */
    internal fun asked(shelf: Shelf) = Asked(page, lit, shelf.has(page), attempt)

    internal data class Asked(val page: Int, val lit: Pair<Int, Int>?, val isThere: Boolean, val attempt: Int)

    fun begin() {
        if (pan == Offset.Zero) pan = room().let { Offset(-it.x, it.y) }
    }

    companion object {
        const val MOST = 5f
    }
}

@Composable
fun rememberMushafState(start: Int): MushafState {
    val scope = rememberCoroutineScope()
    return remember { MushafState(scope, start) }
}

/** The page under the finger, with its neighbours ready at its sides. Pages that are not on the phone yet are fetched. */
@Composable
fun MushafView(state: MushafState, pages: MushafPages, look: MushafLook, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val shelf by pages.shelf.collectAsState()
    val pictures = remember(pages, look) { mutableStateMapOf<Int, Whole>() }
    // The part of a zoomed page that is on the screen, drawn again at full sharpness.
    var sharp by remember(pages, look) { mutableStateOf<Sharp?>(null) }
    val tap by rememberUpdatedState(onTap)
    val life = LocalLifecycleOwner.current

    LaunchedEffect(pages, look, state.view) {
        if (state.view == Size.Zero) return@LaunchedEffect
        state.begin()
        // Nothing is fetched for a screen that nobody sees.
        life.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var last = 0
            snapshotFlow { state.asked(shelf) }.collectLatest { asked ->
                val near = listOf(asked.page, asked.page + 1, asked.page - 1, asked.page + 2).filter { it in 1..Surahs.PAGES }
                pictures.keys.filter { it !in near }.forEach { pictures.remove(it) }
                if (asked.page != last) state.trouble = null
                last = asked.page
                // After the page itself come those that need no connection.
                for (number in near.sortedBy { if (it == asked.page) 0 else if (pages.shelf.value.has(it)) 1 else 2 }) {
                    val scale = state.base
                    // Until the right size is there, the old one is stretched.
                    val old = pictures[number]
                    if (old?.scale == scale && old.lit == asked.lit) continue
                    val trouble = pages.bring(number)
                    if (number == asked.page) state.trouble = trouble
                    if (trouble != null) break
                    withContext(Dispatchers.Default) { whole(pages, number, look, scale, asked.lit) }?.let { pictures[number] = it }
                }
                // Behind a router that stays on nothing tells when the internet is back.
                if (state.trouble != null && state.trouble != Trouble.FULL) {
                    delay(15_000)
                    state.tryQuietly()
                }
            }
        }
    }
    // A page that could not be fetched comes by itself as soon as there is a connection.
    LaunchedEffect(state) { MushafPages.connections(context).collect { if (state.trouble != null) state.tryQuietly() } }
    LaunchedEffect(pages, look, state.view) {
        snapshotFlow {
            // Whether the page is there belongs to it: one that comes while it is zoomed has to become sharp too.
            Triple(state.page to (pictures[state.page] != null), state.scale, state.pan) to Pair(state.moving || state.turn != 0f, state.lit)
        }.collectLatest { (at, now) ->
            val (place, scale, _) = at
            val (page, isThere) = place
            val (moving, lit) = now
            if (sharp?.page != page) sharp = null
            if (!isThere || moving || state.view == Size.Zero || scale <= state.base * 1.02f && scale * MushafPage.WIDTH <= LARGEST) return@collectLatest
            delay(90)
            // It can have been taken off the phone while it is open.
            sharp = if (pages.bring(page) != null) null else withContext(Dispatchers.Default) { part(pages, page, look, state, scale, lit) }
        }
    }
    SideEffect { state.isShown = pictures[state.page] != null }

    LaunchedEffect(state.lit, state.page, pictures[state.page]) {
        val verse = pictures[state.page]?.verse(state.lit).orEmpty()
        if (verse.isNotEmpty()) state.lookAt((verse.minOf { it.top } + verse.maxOf { it.bottom }) / 2)
    }

    val missing = if (state.isShown || shelf.has(state.page)) "" else "، لم تنزل بعد"
    val label = "صفحة ${state.page} من المصحف، سورة ${Surahs.names[Surahs.onPage(state.page) - 1]}$missing"
    Canvas(
        modifier.clipToBounds().onSizeChanged { state.view = it.toSize() }
            .semantics {
                contentDescription = label
                customActions = listOf(
                    CustomAccessibilityAction("الصفحة التالية") { state.turnBy(1); true },
                    CustomAccessibilityAction("الصفحة السابقة") { state.turnBy(-1); true },
                )
            }
            .pointerInput(state) { gestures(state) { tap() } },
    ) {
        drawRect(Color(look.ground))
        val offset = state.turn
        val shift = if (state.turnsAcross) Offset(offset, 0f) else Offset(0f, offset)
        page(pictures[state.page]?.picture, state.corner + shift, state.scale)
        sharp?.takeIf { it.page == state.page }?.let { part ->
            // Drawn for another place or size a moment ago, so it is moved along until the new one is there.
            val ratio = state.scale / part.scale
            page(part.picture, state.corner + shift + Offset(part.left, part.top) * state.scale, ratio * part.scale, part.picture.width / part.scale, part.picture.height / part.scale)
        }
        if (offset != 0f) {
            val next = if (state.turnsAcross == offset > 0) 1 else -1
            val length = if (state.turnsAcross) size.width else size.height
            val beside = shift - (if (state.turnsAcross) Offset(length, 0f) else Offset(0f, length)) * (if (offset > 0) 1f else -1f)
            drawRect(Color(look.ground), beside, size)
            val whole = Size(MushafPage.WIDTH, MushafPage.HEIGHT) * state.scale
            val top = if (whole.height > size.height) 0f else (size.height - whole.height) / 2
            val left = if (whole.width > size.width) size.width - whole.width else (size.width - whole.width) / 2
            page(pictures[state.page + next]?.picture, beside + Offset(left, top), state.scale)
            // A soft line where the two pages meet.
            val edge = if (offset > 0) shift else shift + if (state.turnsAcross) Offset(length, 0f) else Offset(0f, length)
            if (state.turnsAcross) drawLine(LINE, edge, edge + Offset(0f, size.height), 1f * density) else drawLine(LINE, edge, edge + Offset(size.width, 0f), 1f * density)
        }
    }
}

private val LINE = Color(0x40808080)
private const val LARGEST = 1500f

private class Whole(val picture: ImageBitmap, val scale: Float, val lit: Pair<Int, Int>?, private val number: Int, private val ayahs: List<PageAyah>) {
    fun verse(id: Pair<Int, Int>?): List<AyahBox> =
        if (id == null) emptyList() else ayahs.filter { it.surah == id.first && it.ayah == id.second }.flatMap { it.boxes }.map { MushafPainter.placed(number, it) }
}

private class Sharp(val page: Int, val picture: ImageBitmap, val scale: Float, val left: Float, val top: Float)

private fun DrawScope.page(picture: ImageBitmap?, at: Offset, scale: Float, width: Float = MushafPage.WIDTH, height: Float = MushafPage.HEIGHT) {
    if (picture == null) return
    drawImage(
        picture, dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
        dstSize = IntSize((width * scale).roundToInt(), (height * scale).roundToInt()), filterQuality = FilterQuality.Medium,
    )
}

private fun whole(pages: MushafPages, number: Int, look: MushafLook, scale: Float, lit: Pair<Int, Int>?): Whole? {
    val page = pages.page(number, look.style == MushafLook.TAJWEED) ?: return null
    val used = minOf(scale, LARGEST / MushafPage.WIDTH)
    val width = (MushafPage.WIDTH * used).roundToInt().coerceAtLeast(1)
    val height = (MushafPage.HEIGHT * used).roundToInt().coerceAtLeast(1)
    return Whole(MushafPainter.draw(page, look, width, height, used, lit = lit).ready(), scale, lit, number, page.ayahs)
}

private fun part(pages: MushafPages, number: Int, look: MushafLook, state: MushafState, scale: Float, lit: Pair<Int, Int>?): Sharp? {
    val page = pages.page(number, look.style == MushafLook.TAJWEED) ?: return null
    val corner = state.corner
    val left = (-corner.x / scale).coerceAtLeast(0f)
    val top = (-corner.y / scale).coerceAtLeast(0f)
    val width = minOf(state.view.width, (MushafPage.WIDTH - left) * scale).roundToInt().coerceAtLeast(1)
    val height = minOf(state.view.height, (MushafPage.HEIGHT - top) * scale).roundToInt().coerceAtLeast(1)
    return Sharp(number, MushafPainter.draw(page, look, width, height, scale, left, top, lit).ready(), scale, left, top)
}

/** Sent to the screen's own memory ahead of time, so that turning does not wait for it. */
private fun Bitmap.ready(): ImageBitmap {
    prepareToDraw()
    return asImageBitmap()
}

private suspend fun PointerInputScope.gestures(state: MushafState, onTap: () -> Unit) {
    var lastTap = 0L
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        state.stop()
        val tracker = VelocityTracker()
        tracker.addPosition(down.uptimeMillis, down.position)
        var moved = Offset.Zero
        var mode = Mode.WAITING
        var across = true
        var up = down.uptimeMillis
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.filter { it.pressed }
            if (pressed.isEmpty()) {
                up = event.changes.first().uptimeMillis
                break
            }
            if (pressed.size > 1) {
                if (mode == Mode.TURNING) state.settle()
                mode = Mode.ZOOMING
                state.moving = true
                state.zoomBy(event.calculateZoom(), event.calculateCentroid(useCurrent = false))
                state.moveBy(event.calculatePan())
                event.changes.forEach { if (it.positionChanged()) it.consume() }
                continue
            }
            val change = pressed.first()
            val by = change.positionChange()
            tracker.addPosition(change.uptimeMillis, change.position)
            moved += by
            if (mode == Mode.WAITING && moved.getDistance() > viewConfiguration.touchSlop) {
                across = abs(moved.x) >= abs(moved.y)
                mode = if (state.canMove(moved, across)) Mode.MOVING else Mode.TURNING
                state.moving = mode == Mode.MOVING
            }
            when (mode) {
                Mode.MOVING -> state.moveBy(by)
                Mode.TURNING -> state.drag(if (across) by.x else by.y, across)
                else -> Unit
            }
            if (mode != Mode.WAITING) change.consume()
        }
        state.moving = false
        val speed = tracker.calculateVelocity()
        when (mode) {
            Mode.TURNING -> state.release(if (across) speed.x else speed.y, across, density)
            Mode.MOVING -> state.fling(Offset(speed.x, speed.y))
            Mode.ZOOMING -> Unit
            Mode.WAITING -> {
                if (up - down.uptimeMillis >= 400) return@awaitEachGesture
                val part = down.position.x / size.width
                when {
                    // The left edge leads on and the right edge leads back, with no wait for a second tap.
                    state.zoom == 1f && part < 0.2f -> state.turnBy(1)
                    state.zoom == 1f && part > 0.8f -> state.turnBy(-1)
                    up - lastTap < 280 -> {
                        lastTap = 0
                        onTap()
                        state.zoomTo(if (state.zoom > 1.05f) 1f else 2f, down.position)
                    }
                    else -> {
                        lastTap = up
                        onTap()
                    }
                }
            }
        }
    }
}

private enum class Mode { WAITING, TURNING, MOVING, ZOOMING }
