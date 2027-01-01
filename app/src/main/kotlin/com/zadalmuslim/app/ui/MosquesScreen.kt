package com.zadalmuslim.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.Locator
import com.zadalmuslim.app.data.Mosque
import com.zadalmuslim.app.data.Mosques
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.StreetMap
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Qibla
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Streets are never straight: a walk is about this much longer than the line between two places. */
private const val DETOUR = 1.25

/** Farther than this nobody walks, so only the distance is given. */
private const val WALK = 3_000

private fun walk(metres: Int): String? =
    if (metres > WALK) null else Words.minutes((metres * DETOUR / 80).roundToInt().coerceAtLeast(1)) + " سيرًا"

/** [preview] stands in for the phone's location in tests. */
@Composable
fun MosquesScreen(settings: Settings, preview: Place? = null) {
    val context = LocalContext.current
    val stopTyping = rememberStopTyping()
    val scope = rememberCoroutineScope()
    val home = settings.home.place

    var allowed by remember { mutableStateOf(preview == null && Locator.allowed(context)) }
    var refused by remember { mutableStateOf(false) }
    var spot by remember { mutableStateOf(preview?.let { Locator.Spot(it, 12f) }) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = Locator.allowed(context)
        refused = !Locator.exactAllowed(context)
    }
    // It may have been allowed in the settings of the phone meanwhile.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (preview == null) allowed = Locator.allowed(context) }
    val life = LocalLifecycleOwner.current
    LaunchedEffect(allowed, refused) {
        if (allowed) life.repeatOnLifecycle(Lifecycle.State.RESUMED) { Locator.follow(context).collect { spot = it } }
    }

    val here = spot?.place
    // Walking a few steps does not start everything again.
    var from by remember { mutableStateOf(here ?: home) }
    LaunchedEffect(here, home) {
        val now = here ?: home
        if (Qibla.distanceKm(from, now) > 0.03) from = now
    }
    val network = networkCount()
    val near by produceState<List<Pair<Mosque, Int>>?>(null, from, network) {
        val known = withContext(Dispatchers.IO) { Mosques.get(context).around(from) }
        value = withContext(Dispatchers.Default) { Mosques.nearest(known, from, 400) }
        val more = StreetMap.get(context).mosquesNear(from)
        if (more.isNotEmpty()) value = withContext(Dispatchers.Default) { Mosques.nearest(Mosques.together(known, more), from, 400) }
    }

    var term by rememberSaveable { mutableStateOf("") }
    val found = remember(near, term) {
        val wanted = Cities.plain(term)
        // Each place once: the list is keyed by it.
        near.orEmpty().filter { wanted.isEmpty() || wanted in Cities.plain(it.first.name) }.distinctBy { it.first.place }
    }
    var picked by remember { mutableStateOf<Mosque?>(null) }
    val chosen = found.find { it.first == picked } ?: found.firstOrNull()

    val map = rememberMapState(from)
    var moved by rememberSaveable { mutableStateOf(false) }
    // Opens on the user and the nearest few, until the map is moved by hand.
    LaunchedEffect(near, map.size) {
        val list = near ?: return@LaunchedEffect
        if (moved || map.size.width == 0) return@LaunchedEffect
        val reach = list.getOrNull(2)?.second ?: list.lastOrNull()?.second ?: 1_000
        map.jump(from, map.zoomFor(reach.toDouble(), from.latitude).coerceIn(13f, 16.5f))
    }
    // In a car the map goes along with the user, until it is moved by hand. The button of the place brings it back.
    LaunchedEffect(here) {
        if (here != null && !moved && map.size.width != 0) map.flyTo(here)
    }
    val pins = remember(found) { found.map { (mosque, far) -> Pin(mosque, metres(far)) } }
    var streets by remember { mutableStateOf(true) }

    fun show(mosque: Mosque) {
        picked = mosque
        moved = true
        stopTyping()
        scope.launch { map.flyTo(mosque.place, map.zoom.coerceAtLeast(15f)) }
    }

    val typing = isTyping()
    val mapPart: @Composable BoxScope.() -> Unit = {
        MapView(map, pins, chosen?.first, here, spot?.accuracy ?: 0f, network, Modifier.fillMaxSize(), { streets = it }, { moved = true }) { show(it) }
        if (!typing) MapButtons(map, here != null, streets) {
            moved = false
            when {
                here != null -> scope.launch { map.flyTo(here, map.zoom.coerceAtLeast(15f)) }
                !allowed && refused -> Phone.openDetails(context)
                !allowed -> ask.launch(Locator.EXACT)
                !Locator.switchedOn(context) -> Phone.openLocation(context)
            }
        }
        Row(
            Modifier.padding(WindowInsets.statusBars.asPaddingValues()).padding(horizontal = 16.dp, vertical = 12.dp).widthIn(max = CONTENT_WIDTH)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchField(term, { term = it }, "ابحث عن مسجد قريب", Modifier.weight(1f).shadow(6.dp, RoundedCornerShape(12.dp)), background = palette.ground)
            if (!typing) SettingsButton(background = palette.ground)
        }
    }
    val listPart: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier, rememberLazyListState(), PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp)) {
            if (here == null) {
                item(key = "ask") {
                    AskCard(settings.home.city, allowed, refused, context, { ask.launch(Locator.EXACT) })
                    Gap(10.dp)
                }
            } else if (spot!!.accuracy > 400 && !Locator.exactAllowed(context)) {
                item(key = "rough") {
                    Card(color = palette.tint) {
                        Text("المسافات تقريبية، لأن الهاتف يعطينا موقعك التقريبي فقط.", Modifier.padding(top = 10.dp), 14.sp)
                        SoftButton("اسمح بالموقع الدقيق", { if (refused) Phone.openDetails(context) else ask.launch(Locator.EXACT) }, Modifier.padding(vertical = 8.dp), background = palette.ground)
                    }
                    Gap(10.dp)
                }
            }
            if (chosen != null) {
                item(key = "chosen") { ChosenCard(chosen, context) }
                items(found.filter { it != chosen }.take(60), key = { "${it.first.place}" }) { (mosque, far) -> MosqueRow(mosque, far) { show(mosque) } }
            } else if (near != null) {
                item(key = "none") {
                    Text(
                        if (term.isBlank()) "لا نعرف مسجدًا في هذه المنطقة." else "لا يوجد مسجد بهذا الاسم قريبًا منك.",
                        Modifier.fillMaxWidth().padding(24.dp), color = palette.muted, align = TextAlign.Center,
                    )
                }
            }
        }
    }

    val wide = isWide()
    val short = isShort()
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    BoxWithConstraints(Modifier.fillMaxSize().background(palette.ground)) {
        if (wide) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1.2f), content = mapPart)
                listPart(Modifier.weight(1f).padding(WindowInsets.statusBars.asPaddingValues()))
            }
        } else {
            // While one types, the list of what is found gets the room of the map.
            val sheet = if (typing) maxHeight - top - 76.dp else maxHeight * (if (short) 0.4f else 0.48f)
            Box(Modifier.fillMaxWidth().height(maxHeight - sheet + 20.dp), content = mapPart)
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(sheet).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(palette.ground),
                contentAlignment = Alignment.TopCenter,
            ) { listPart(Modifier.widthIn(max = CONTENT_WIDTH)) }
        }
    }
}

@Composable
private fun BoxScope.MapButtons(map: MapState, located: Boolean, streets: Boolean, onHere: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    Column(Modifier.align(Alignment.BottomEnd).padding(end = 12.dp, bottom = 32.dp), Arrangement.spacedBy(8.dp)) {
        val shape = RoundedCornerShape(14.dp)
        val look = Modifier.shadow(4.dp, shape)
        RoundButton(R.drawable.ic_plus, "قرّب الخريطة", { scope.launch { map.zoomBy(1f) } }, look, palette.ground, palette.accent, shape, iconSize = 20.dp)
        RoundButton(R.drawable.ic_minus, "بعّد الخريطة", { scope.launch { map.zoomBy(-1f) } }, look, palette.ground, palette.accent, shape, iconSize = 20.dp)
        RoundButton(R.drawable.ic_target, if (located) "مكاني" else "حدّد موقعي", onHere, look, palette.ground, palette.accent, shape)
    }
    val note = RoundedCornerShape(9.dp)
    Column(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 28.dp, end = 76.dp), Arrangement.spacedBy(6.dp)) {
        if (!streets) {
            Text(
                "الشوارع تحتاج إلى الإنترنت. المساجد واتجاهاتها ومسافاتها صحيحة دونه.",
                Modifier.widthIn(max = 260.dp).clip(note).background(palette.ground).padding(horizontal = 10.dp, vertical = 6.dp), 13.sp,
            )
        }
        Text(
            "© OpenMapTiles © OpenStreetMap", Modifier.pressable("مصدر الخريطة: OpenFreeMap وOpenMapTiles والمساهمون في OpenStreetMap") {
                Phone.openWeb(context, "https://www.openstreetmap.org/copyright")
            }.clip(note).background(palette.ground).padding(horizontal = 9.dp, vertical = 3.dp),
            11.sp.upTo(1.2f), color = palette.muted, direction = androidx.compose.ui.text.style.TextDirection.Ltr,
        )
    }
}

@Composable
private fun AskCard(city: String, allowed: Boolean, refused: Boolean, context: Context, onAsk: () -> Unit) = Card(color = palette.tint) {
    val off = allowed && !Locator.switchedOn(context)
    Text(
        when {
            off -> "الموقع مطفأ في هاتفك، فالمسافات من وسط $city."
            allowed -> "نبحث عن مكانك، والمسافات الآن من وسط $city."
            else -> "المسافات من وسط $city. اسمح بموقعك لترى الأقرب إليك، ولا يخرج موقعك من هاتفك."
        },
        Modifier.padding(top = 10.dp, bottom = if (allowed && !off) 10.dp else 0.dp), 14.sp,
    )
    when {
        off -> SoftButton("شغّل الموقع", { Phone.openLocation(context) }, Modifier.padding(vertical = 8.dp), background = palette.ground)
        !allowed -> SoftButton(
            if (refused) "افتح إعدادات الهاتف" else "استعمل موقعي", { if (refused) Phone.openDetails(context) else onAsk() },
            Modifier.padding(vertical = 8.dp), background = palette.ground,
        )
    }
}

@Composable
private fun ChosenCard(chosen: Pair<Mosque, Int>, context: Context) {
    val (mosque, far) = chosen
    val tight = isTight()
    val route = @Composable { modifier: Modifier ->
        SoftButton("أرني الطريق", { Phone.openRoute(context, mosque) }, modifier, background = palette.button, color = palette.onButton)
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.amberCard).padding(horizontal = 14.dp, vertical = 12.dp).semantics { selected = true },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(palette.ground), contentAlignment = Alignment.Center) {
                Icon(R.drawable.ic_mosque, 24.dp, palette.amber)
            }
            Column(Modifier.weight(1f)) {
                Heading(mosque.title, size = 18.sp)
                Text(listOfNotNull(walk(far), metres(far)).joinToString("، "), size = 14.sp, color = palette.muted)
            }
            if (!tight) route(Modifier)
        }
        // A long name needs the whole width on a narrow phone.
        if (tight) route(Modifier.fillMaxWidth().padding(top = 10.dp))
    }
    Gap(4.dp)
}

@Composable
private fun MosqueRow(mosque: Mosque, far: Int, onClick: () -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).pressable(onClick = onClick).padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(R.drawable.ic_pin, 21.dp, palette.accent)
        Text(mosque.title, Modifier.weight(1f), 16.sp, lineHeight = 1.4.em, maxLines = 2)
        walk(far)?.let { Text(it.removeSuffix(" سيرًا"), size = 14.sp, color = palette.muted) }
        Text(metres(far), Modifier.widthIn(min = 58.dp), 15.sp, FontWeight.SemiBold, align = TextAlign.End)
    }
    Line()
}

/** Goes up each time the phone gets a connection, so that the map tries again by itself. */
@Composable
private fun networkCount(): Int {
    val context = LocalContext.current
    var count by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val main = android.os.Handler(android.os.Looper.getMainLooper())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                main.post { count++ }
            }
        }
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        val listening = try {
            manager.registerNetworkCallback(request, callback)
            true
        } catch (_: RuntimeException) {
            // Android allows an app only so many of these. The map then loads when it is moved.
            false
        }
        onDispose { if (listening) manager.unregisterNetworkCallback(callback) }
    }
    return count
}
