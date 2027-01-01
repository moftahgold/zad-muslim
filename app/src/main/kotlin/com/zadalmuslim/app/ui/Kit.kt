package com.zadalmuslim.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import com.zadalmuslim.app.R
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Wider than this, on tablets and folded out phones, content stays in the middle. */
val CONTENT_WIDTH = 600.dp

@Composable
private fun window(): DpSize = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.toSize().toDpSize() }

/** True when the window is wide but low, as on a phone that lies on its side. */
@Composable
fun isLow(): Boolean = window().let { it.height < 480.dp && it.width >= 520.dp }

/** True on phones with little height, whichever way they are held. */
@Composable
fun isShort(): Boolean = window().height < 620.dp

/** True when the window is clearly wider than high, whether or not a keyboard covers a part of it. */
@Composable
fun isWide(): Boolean = window().let { it.width > it.height * 1.15f }

/** True while the keyboard is on the screen, which leaves about half of a small phone. */
@Composable
fun isTyping(): Boolean = WindowInsets.ime.getBottom(LocalDensity.current) > 0

/** True while the keyboard leaves so little of a small phone that only what is typed and what it finds should stay. */
@Composable
fun isCramped(): Boolean = LocalConfiguration.current.screenHeightDp < 700 && isTyping()

/** Closes the keyboard. Before Android 9 the field gets the focus right back, so the keyboard is told by itself. */
@Composable
fun rememberStopTyping(): () -> Unit {
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    return {
        focus.clearFocus()
        keyboard?.hide()
    }
}

/** True when long labels do not fit beside each other: on a narrow phone, or when the text of the phone is large. */
@Composable
fun isTight(): Boolean = minOf(window().width, CONTENT_WIDTH) / LocalDensity.current.fontScale < 350.dp

/** Stops growing with the text size of the phone at [most] times, for places that cannot grow with it. */
@Composable
fun TextUnit.upTo(most: Float): TextUnit = with(LocalDensity.current) { minOf(toDp(), (value * most).dp).toSp() }

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = palette.ink,
    align: TextAlign = TextAlign.Start,
    lineHeight: TextUnit = 1.5.em,
    maxLines: Int = Int.MAX_VALUE,
    family: FontFamily = Plex,
    direction: TextDirection = TextDirection.Rtl,
    spacing: TextUnit = 0.sp,
) = BasicText(
    text = text,
    modifier = modifier,
    style = TextStyle(
        color = color, fontSize = size, fontWeight = weight, fontFamily = family, textAlign = align,
        lineHeight = lineHeight, textDirection = direction, letterSpacing = spacing,
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    ),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier, size: TextUnit = 17.sp, align: TextAlign = TextAlign.Start) =
    Text(text, modifier.semantics { heading() }, size, FontWeight.SemiBold, align = align)

/** Decorative unless [label] is given. Arrows that point backwards or forwards are already drawn for right to left. */
@Composable
fun Icon(@DrawableRes id: Int, size: Dp = 22.dp, color: Color = palette.ink, label: String? = null, modifier: Modifier = Modifier) =
    Image(painterResource(id), label, modifier.size(size), colorFilter = ColorFilter.tint(color))

/** Everything that can be pressed answers by shrinking a little. */
@Composable
fun Modifier.pressable(
    label: String? = null,
    enabled: Boolean = true,
    role: Role = Role.Button,
    onClick: () -> Unit,
): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, tween(120), label = "press")
    return this
        .scale(scale)
        .clickable(source, indication = null, enabled = enabled, onClickLabel = null, role = role, onClick = onClick)
        .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
        .then(if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.38f })
}

@Composable
fun RoundButton(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    background: Color = palette.pill,
    color: Color = palette.ink,
    shape: Shape = CircleShape,
    size: Dp = 48.dp,
    iconSize: Dp = 22.dp,
    enabled: Boolean = true,
) = Box(
    modifier.size(size).pressable(label, enabled, onClick = onClick).clip(shape).background(background),
    contentAlignment = Alignment.Center,
) { Icon(icon, iconSize, color) }

@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 56.dp, size: TextUnit = 17.sp) = Box(
    modifier.heightIn(min = height).pressable(onClick = onClick).clip(RoundedCornerShape(14.dp))
        .background(Brush.linearGradient(listOf(palette.button, palette.deep))).padding(horizontal = 18.dp, vertical = 8.dp),
    contentAlignment = Alignment.Center,
) { Text(text, size = size, weight = FontWeight.SemiBold, color = palette.onButton, align = TextAlign.Center) }

@Composable
fun SoftButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 48.dp,
    size: TextUnit = 15.sp,
    background: Color = palette.card,
    color: Color = palette.accent,
    enabled: Boolean = true,
) = Box(
    modifier.heightIn(min = height).pressable(enabled = enabled, onClick = onClick)
        .then(if (background == palette.card) Modifier.glass(RoundedCornerShape(12.dp)) else Modifier.clip(RoundedCornerShape(12.dp)).background(background))
        .padding(horizontal = 14.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
) { Text(text, size = size, weight = FontWeight.Medium, color = color, align = TextAlign.Center) }

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = palette.card, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth()
        .then(if (color == palette.card) Modifier.glass(RoundedCornerShape(18.dp)) else Modifier.clip(RoundedCornerShape(18.dp)).background(color))
        .padding(horizontal = 16.dp, vertical = 2.dp),
    content = content,
)

/**
 * Glass, as in the approved design: a light fill that runs from one corner to the other, a bright rim that
 * fades towards the bottom, and the soft lights of [Backdrop] shining through. No blur, so that it works on
 * every phone the app runs on.
 */
@Composable
fun Modifier.glass(shape: Shape = RoundedCornerShape(18.dp)): Modifier {
    val colors = palette
    return this
        .clip(shape)
        .background(Brush.linearGradient(listOf(colors.glassTop, colors.glassBottom)), shape)
        .border(1.dp, Brush.verticalGradient(listOf(colors.glassEdge, colors.glassEdge.copy(alpha = colors.glassEdge.alpha * 0.35f))), shape)
}

/** The ground of every screen: its colour, the soft lights that the glass lets through, and the pattern fading down. */
@Composable
fun Backdrop(modifier: Modifier = Modifier, pattern: Boolean = true, ground: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    val colors = palette
    Box(if (ground) modifier.background(colors.ground).drawBehind { drawGlows(colors) } else modifier) {
        if (pattern) Box(Modifier.matchParentSize().girih(fadeDown = true, reach = 0.55f))
        content()
    }
}

/** Where the lights stand, as parts of the width and height, and how wide each one is. */
private val glowSpots = listOf(
    Triple(0.86f, 0.06f, 0.62f), Triple(0.12f, 0.20f, 0.55f), Triple(0.92f, 0.48f, 0.58f), Triple(0.08f, 0.72f, 0.60f), Triple(0.70f, 0.94f, 0.50f),
)

internal fun DrawScope.drawGlows(colors: Palette) {
    colors.glows.forEachIndexed { i, color ->
        val (x, y, r) = glowSpots[i % glowSpots.size]
        val center = Offset(size.width * x, size.height * y)
        val radius = size.width * r
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = color.alpha * if (colors.dark) 0.55f else 0.75f), Color.Transparent), center, radius), radius, center)
    }
}

@Composable
fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line))

@Composable
fun Switch(on: Boolean, label: String, onChange: (Boolean) -> Unit) {
    val x by animateDpAsState(if (on) 24.dp else 0.dp, spring(dampingRatio = 0.75f, stiffness = 500f), label = "switch")
    val track by animateColorAsState(if (on) palette.switchOn else palette.switchOff, tween(180), label = "track")
    Box(
        Modifier.size(56.dp, 48.dp)
            .toggleable(on, remember { MutableInteractionSource() }, null, role = Role.Switch, onValueChange = onChange)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(56.dp, 32.dp).clip(CircleShape).background(track).padding(3.dp)) {
            Box(Modifier.offset(x = x).size(26.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape))
        }
    }
}

/** A row of a settings card: icon, name, a line about it, and what stands at the end. */
@Composable
fun SettingRow(
    title: String,
    about: String? = null,
    @DrawableRes icon: Int? = null,
    amber: Boolean = false,
    last: Boolean = false,
    onClick: (() -> Unit)? = null,
    end: @Composable RowScope.() -> Unit = {},
) = Column {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.pressable(onClick = onClick) else Modifier)
            .heightIn(min = 66.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (icon != null) {
            Box(Modifier.size(42.dp).background(palette.tint, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, 21.dp, palette.accent)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, size = 16.sp, weight = FontWeight.Medium, lineHeight = 1.45.em)
            if (about != null) Text(about, size = 13.sp, color = palette.muted, lineHeight = 1.45.em)
        }
        end()
    }
    if (!last) Line()
}

@Composable
fun Chevron(color: Color = palette.accent) = Icon(R.drawable.ic_chevron_left, 20.dp, color)

@Composable
fun Stepper(value: String, less: String, more: String, onLess: (() -> Unit)?, onMore: (() -> Unit)?, valueWidth: Dp = 34.dp) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton(R.drawable.ic_minus, less, onLess)
        Text(value, Modifier.widthIn(min = valueWidth), 16.sp, FontWeight.SemiBold, align = TextAlign.Center, direction = TextDirection.Ltr)
        StepButton(R.drawable.ic_plus, more, onMore)
    }

@Composable
fun StepButton(@DrawableRes icon: Int, label: String, onClick: (() -> Unit)?, shape: Shape = RoundedCornerShape(14.dp)) = RoundButton(
    icon, label, onClick ?: {}, background = palette.tint, color = palette.accent, shape = shape, iconSize = 18.dp, enabled = onClick != null,
)

/** Choices side by side, with a thumb that slides to the chosen one. */
@Composable
fun Switcher(
    names: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    background: Color = palette.pill,
    thumb: Color = palette.button,
    onThumb: Color = palette.onButton,
) = BoxWithConstraints(
    modifier.fillMaxWidth()
        .then(if (background == palette.pill) Modifier.glass(RoundedCornerShape(16.dp)) else Modifier.clip(RoundedCornerShape(16.dp)).background(background))
        .padding(4.dp),
) {
    val step = (maxWidth + 4.dp) / names.size
    val x by animateDpAsState(step * chosen, spring(dampingRatio = 0.8f, stiffness = 380f), label = "thumb")
    Box(
        Modifier.offset(x = x).width(step - 4.dp).height(48.dp).clip(RoundedCornerShape(12.dp))
            .background(if (thumb == palette.button) Brush.linearGradient(listOf(palette.button, palette.deep)) else SolidColor(thumb)),
    )
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(4.dp)) {
        names.forEachIndexed { i, name ->
            Box(
                Modifier.weight(1f).height(48.dp)
                    .selectable(i == chosen, remember { MutableInteractionSource() }, null, role = Role.Tab) { onChoose(i) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    name, size = 15.sp.upTo(if (names.size > 3) 1.2f else 1.3f), maxLines = 1, align = TextAlign.Center,
                    weight = if (i == chosen) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (i == chosen) onThumb else palette.ink,
                )
            }
        }
    }
}

@Composable
fun Chips(names: List<String>, chosen: Int, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) =
    androidx.compose.foundation.lazy.LazyRow(
        modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(names.size) { i ->
            val on = i == chosen
            Box(
                Modifier.height(48.dp)
                    .then(if (on) Modifier.clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(palette.button, palette.deep))) else Modifier.glass(RoundedCornerShape(14.dp)))
                    .selectable(on, role = Role.Tab) { onChoose(i) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text(names[i], weight = FontWeight.Medium, color = if (on) palette.onButton else palette.ink, maxLines = 1) }
        }
    }

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, background: Color = palette.card) = Row(
    modifier.fillMaxWidth().heightIn(min = 52.dp)
        .then(if (background == palette.card) Modifier.glass(RoundedCornerShape(16.dp)) else Modifier.clip(RoundedCornerShape(16.dp)).background(background))
        .padding(horizontal = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    val stopTyping = rememberStopTyping()
    Icon(R.drawable.ic_search, 22.dp, palette.muted)
    BasicTextField(
        value, onChange, Modifier.weight(1f).semantics { contentDescription = hint },
        textStyle = TextStyle(color = palette.ink, fontSize = 16.sp, fontFamily = Plex, textDirection = TextDirection.Content),
        singleLine = true,
        cursorBrush = SolidColor(palette.gold),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { stopTyping() }),
        decorationBox = { field ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty()) Text(hint, size = 16.sp, color = palette.muted, maxLines = 1)
                field()
            }
        },
    )
    if (value.isNotEmpty()) {
        RoundButton(R.drawable.ic_close, "امسح البحث", { onChange("") }, background = Color.Transparent, color = palette.muted, iconSize = 18.dp, size = 44.dp)
    }
}

/** From right to left like everything else. Moves in steps of five, also for screen readers. */
@Composable
fun VolumeSlider(percent: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier, onDone: () -> Unit = {}) {
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val accent = palette.accent
    val line = palette.line
    val ground = palette.ground
    fun step(x: Float, width: Float) = (((1 - x / width) * 20).roundToInt() * 5).coerceIn(0, 100)
    Box(
        modifier.height(48.dp)
            .semantics {
                contentDescription = "مستوى صوت الأذان"
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(percent.toFloat(), 0f..100f, 19)
                setProgress { change((it / 5).roundToInt() * 5); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { change(step(it.x, size.width.toFloat())); done() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { done() }, onDragCancel = { done() }) { p, _ ->
                    p.consume()
                    change(step(p.position.x, size.width.toFloat()))
                }
            }
            .drawBehind {
                val y = size.height / 2
                val r = 13.dp.toPx()
                val x = size.width - r - (size.width - 2 * r) * percent / 100f
                val w = 8.dp.toPx()
                drawLine(line, Offset(w / 2, y), Offset(size.width - w / 2, y), w, StrokeCap.Round)
                if (percent > 0) drawLine(accent, Offset(x, y), Offset(size.width - w / 2, y), w, StrokeCap.Round)
                drawCircle(ground, r, Offset(x, y))
                drawCircle(accent, r - 1.5.dp.toPx(), Offset(x, y), style = Stroke(3.dp.toPx()))
            },
    )
}

@Composable
fun ProgressLine(part: Float, modifier: Modifier = Modifier, color: Color = palette.button, track: Color = palette.line) {
    val shown by animateFloatAsState(part.coerceIn(0f, 1f), tween(350), label = "progress")
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(track).clearAndSetSemantics {}) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shown).clip(CircleShape).background(color))
    }
}

/**
 * The pattern that the reader chose, in soft gold, repeated across. It fades towards one side, or downwards
 * over the top [reach] of the height, so that it never stands behind what is to be read.
 */
@Composable
fun Modifier.girih(fadeDown: Boolean = false, reach: Float = 1f): Modifier {
    val color = palette.pattern
    val kind = LocalPattern.current
    return this.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen, clip = true).drawWithCache {
        val unit = 1.dp.toPx()
        val tile = Patterns.tile(kind)
        val tileW = tile.width * unit
        val tileH = tile.height * unit
        val fade = if (fadeDown) {
            Brush.verticalGradient(0f to Color.Black, reach * 0.35f to Color.Black, reach to Color.Transparent, endY = size.height)
        } else {
            Brush.horizontalGradient(listOf(Color.Black, Color.Black.copy(alpha = 0.12f)))
        }
        val stroke = Stroke(1f)
        val until = if (fadeDown) size.height * reach else size.height
        onDrawBehind {
            var x = 0f
            while (x < size.width) {
                var y = 0f
                while (y < until) {
                    withTransform({ translate(x, y); scale(unit, unit, Offset.Zero) }) {
                        drawPath(tile.path, color, style = stroke)
                    }
                    y += tileH
                }
                x += tileW
            }
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    }
}

/**
 * The frame of nearly every screen: a patterned top with the title, and a sheet with round corners
 * that slides over it. The title bar stays, and gets a ground of its own once something is under it.
 */
@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    heroHeight: Dp = 300.dp,
    state: LazyListState = rememberLazyListState(),
    bottomBar: Boolean = false,
    header: (@Composable RowScope.(scrolled: Boolean) -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {
        NightButton()
        SettingsButton()
    },
    hero: @Composable BoxScope.() -> Unit = {},
    footer: (@Composable ColumnScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = if (bottomBar || footer != null) 0.dp else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val scrolled by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 24 }
    }
    // Over the main screens the ground lies under the bar too, so it is drawn once for both. See Root.
    Backdrop(Modifier.fillMaxSize(), ground = !bottomBar) { Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(Modifier.fillMaxSize(), state, contentPadding = PaddingValues(bottom = bottom + 20.dp)) {
                item(key = "hero", contentType = "hero") {
                    // Grows when the text of the phone is large. Pictures in it use matchParentSize.
                    // The pattern and the lights lie behind the whole screen, so the top needs no ground of its own.
                    Box(Modifier.fillMaxWidth().heightIn(min = heroHeight + top).clipToBounds()) {
                        Box(
                            Modifier.align(Alignment.TopCenter).widthIn(max = CONTENT_WIDTH).fillMaxWidth()
                                .heightIn(min = heroHeight + top).padding(top = top, bottom = 14.dp),
                            content = hero,
                        )
                    }
                }
                content()
            }
            val bar by animateColorAsState(if (scrolled) palette.ground.copy(alpha = 0.94f) else palette.ground.copy(alpha = 0f), tween(180), label = "bar")
            Row(
                Modifier.fillMaxWidth().background(bar).padding(top = top).height(72.dp).padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (header != null) {
                    header(scrolled)
                } else {
                    if (onBack != null) RoundButton(R.drawable.ic_chevron_right, "رجوع", onBack)
                    Heading(title, Modifier.weight(1f).padding(horizontal = if (onBack == null) 4.dp else 0.dp), 22.sp)
                }
                actions()
            }
        }
        // The keyboard needs the room, and closing it brings the buttons back.
        if (footer != null && !isTyping()) {
            Line()
            Column(
                Modifier.fillMaxWidth().background(palette.ground).background(palette.nav)
                    .padding(WindowInsets.navigationBars.asPaddingValues()).padding(horizontal = 16.dp, vertical = 12.dp),
                content = footer,
            )
        }
    } }
}

/** One part of a [Page], with the margins of the design and in the middle of wide screens. */
fun LazyListScope.section(key: String, content: @Composable ColumnScope.() -> Unit) = item(key = key) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().padding(horizontal = 14.dp), content = content)
    }
}

@Composable
fun Gap(size: Dp) = Spacer(Modifier.size(size))

/** Ticks on the second, or on the minute when that is all a screen shows. */
@Composable
fun rememberNow(every: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(every) {
        while (true) {
            now = System.currentTimeMillis()
            delay(every - now % every)
        }
    }
    return now
}

/** Text that a ring or an arrow of the design rotates with. */
fun Modifier.turned(degrees: Float): Modifier = rotate(degrees)
