package com.zadalmuslim.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.data.Locator
import com.zadalmuslim.app.data.Settings
import kotlinx.coroutines.launch

/** What is happening with the phone's location. */
enum class Finding { IDLE, SEARCHING, FOUND, REFUSED, SWITCHED_OFF, FAILED }

class LocationState(val finding: Finding, val start: () -> Unit)

/** Asks for the location when needed, then sets the city by it. */
@Composable
fun rememberLocation(onFound: () -> Unit = {}): LocationState {
    val context = LocalContext.current
    val change = rememberChange()
    val scope = rememberCoroutineScope()
    var finding by remember { mutableStateOf(Finding.IDLE) }

    fun search() {
        if (finding == Finding.SEARCHING) return
        if (!Locator.switchedOn(context)) {
            finding = Finding.SWITCHED_OFF
            return
        }
        finding = Finding.SEARCHING
        scope.launch {
            val place = Locator.find(context)
            if (place == null) {
                finding = Finding.FAILED
                return@launch
            }
            val home = Locator.home(context, place)
            change { it.copy(home = home, followLocation = true) }
            finding = Finding.FOUND
            onFound()
        }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) search() else finding = Finding.REFUSED
    }
    return LocationState(finding) { if (Locator.allowed(context)) search() else ask.launch(Locator.PERMISSION) }
}

/** When the app comes to the front and the user has moved, the times move along without a question. */
@Composable
fun FollowLocation(settings: Settings) {
    val context = LocalContext.current
    val change = rememberChange()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!settings.followLocation || !Locator.allowed(context) || !Locator.switchedOn(context)) return@LifecycleEventEffect
        scope.launch {
            val place = Locator.find(context) ?: return@launch
            if (Locator.isNear(place, settings.home.place)) return@launch
            val home = Locator.home(context, place)
            change { if (it.followLocation) it.copy(home = home) else it }
        }
    }
}
