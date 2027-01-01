package com.zadalmuslim.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R

enum class Screen {
    HOME, QURAN, QIBLA, ADHKAR, MOSQUES,
    READER, TASBIH, TRACK, RAMADAN, SETTINGS, ALERTS, SOUND, CITY, MATCH, PHONE, PRIVACY, MUEZZINS, OCCASIONS,
}

/** The screens opened so far, the one on show last, each with a number it may need. */
class Nav(val stack: SnapshotStateList<Pair<Screen, Int>>) {
    val now: Pair<Screen, Int> get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1

    fun open(screen: Screen, argument: Int = 0) {
        if (now != screen to argument) stack.add(screen to argument)
    }

    /** The five main screens do not pile up: back from any of them leads to the first. */
    fun tab(screen: Screen) {
        if (now.first == screen) return
        stack.removeRange(1, stack.size)
        if (screen != Screen.HOME) stack.add(screen to 0)
    }

    fun back() {
        if (canGoBack) stack.removeAt(stack.lastIndex)
    }

    companion object {
        val saver = Saver<Nav, List<Int>>(
            save = { nav -> nav.stack.flatMap { listOf(it.first.ordinal, it.second) } },
            restore = { saved -> Nav(saved.chunked(2) { Screen.entries[it[0]] to it[1] }.toMutableStateList()) },
        )
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("no navigation") }

private class Tab(val screen: Screen, val name: String, @param:DrawableRes val icon: Int)

private val tabs = listOf(
    Tab(Screen.HOME, "الصلاة", R.drawable.ic_moon),
    Tab(Screen.QURAN, "المصحف", R.drawable.ic_quran),
    Tab(Screen.QIBLA, "القبلة", R.drawable.ic_kaaba),
    Tab(Screen.ADHKAR, "الأذكار", R.drawable.ic_dua),
    Tab(Screen.MOSQUES, "المساجد", R.drawable.ic_mosque),
)

/** A capsule of glass that floats over the ground, with a soft pill of the colour under the open tab. */
@Composable
fun BottomBar(current: Screen, onOpen: (Screen) -> Unit) = Box(
    Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.navigationBars).padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
    contentAlignment = Alignment.Center,
) {
    Row(
        Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().shadow(8.dp, RoundedCornerShape(28.dp), ambientColor = palette.accent.copy(alpha = 0.3f), spotColor = palette.accent.copy(alpha = 0.3f))
            .background(palette.ground, RoundedCornerShape(28.dp)).glass(RoundedCornerShape(28.dp))
            .padding(horizontal = 6.dp, vertical = 6.dp).selectableGroup(),
    ) {
        for (tab in tabs) {
            val on = tab.screen == current
            val color = if (on) palette.accent else palette.muted
            Column(
                Modifier.weight(1f).heightIn(min = 54.dp).clip(RoundedCornerShape(22.dp)).background(if (on) palette.tint else Color.Transparent)
                    .selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab) { onOpen(tab.screen) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
            ) {
                Icon(tab.icon, 23.dp, color)
                Text(tab.name, size = 12.sp.upTo(1.25f), weight = if (on) FontWeight.Bold else FontWeight.Normal, color = color, maxLines = 1)
            }
        }
    }
}
