package com.zadalmuslim.app.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.core.location.LocationListenerCompat
import androidx.core.location.LocationManagerCompat
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Qibla
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.roundToInt

/** Where the phone is, from the system itself, so it also works on phones without Google services. */
object Locator {
    const val PERMISSION = Manifest.permission.ACCESS_COARSE_LOCATION

    /** Asked for on the map of mosques only. From Android 12 the user may still answer with the rough place. */
    val EXACT = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, PERMISSION)

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED

    fun exactAllowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun switchedOn(context: Context): Boolean = LocationManagerCompat.isLocationEnabled(manager(context))

    /** Null when the phone does not know, for example in airplane mode right after a restart. */
    @SuppressLint("MissingPermission")
    suspend fun find(context: Context): Place? {
        if (!allowed(context)) return null
        val manager = manager(context)
        val sources = sources(manager)
        return try {
            val known = sources.mapNotNull { manager.getLastKnownLocation(it) }.maxByOrNull { it.time }
            if (known != null && abs(System.currentTimeMillis() - known.time) < 10 * MINUTE_MS) return known.place
            val fresh = sources.firstNotNullOfOrNull { source ->
                withTimeoutOrNull(12_000) { ask(context, manager, source) }
            }
            (fresh ?: known)?.place
        } catch (_: SecurityException) {
            null
        }
    }

    /** Where the user is and how sure the phone is, in metres. It is never stored. */
    data class Spot(val place: Place, val accuracy: Float)

    /** Follows the user, from what the phone last knew to what the satellites say, which also works in airplane mode. */
    @SuppressLint("MissingPermission")
    fun follow(context: Context): Flow<Spot> = callbackFlow {
        val manager = manager(context)
        var best: Location? = null
        fun offer(new: Location) {
            val old = best
            // A fix a little less sure than the last one still counts, so that the place keeps up with a car.
            val better = old == null || new.accuracy <= maxOf(old.accuracy * 1.5f, 30f) || new.time - old.time > 5_000
            if (!better) return
            best = new
            trySend(Spot(Place(new.latitude, new.longitude), new.accuracy))
        }
        val listener = LocationListenerCompat { offer(it) }
        try {
            val sources = sources(manager) + if (exactAllowed(context) && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                listOf(LocationManager.GPS_PROVIDER)
            } else {
                emptyList()
            }
            sources.mapNotNull { manager.getLastKnownLocation(it) }
                .filter { System.currentTimeMillis() - it.time < 10 * MINUTE_MS }.minByOrNull { it.accuracy }?.let(::offer)
            for (source in sources) manager.requestLocationUpdates(source, 2_000, 3f, listener, Looper.getMainLooper())
        } catch (_: SecurityException) {
            // Taken back while the map was open.
        }
        awaitClose { manager.removeUpdates(listener) }
    }

    /** The city for a place. The place itself is kept, because a big city is wider than a minute of sun. */
    suspend fun home(context: Context, place: Place): Home = withContext(Dispatchers.IO) {
        Cities.load(context).nearest(place).home.copy(place = place)
    }

    /** Below this the times do not change, so there is nothing to update. */
    fun isNear(a: Place, b: Place): Boolean = Qibla.distanceKm(a, b) < 3

    @SuppressLint("MissingPermission")
    private suspend fun ask(context: Context, manager: LocationManager, source: String): Location? =
        suspendCancellableCoroutine { waiting ->
            val cancel = CancellationSignal()
            waiting.invokeOnCancellation { cancel.cancel() }
            LocationManagerCompat.getCurrentLocation(manager, source, cancel, context.mainExecutorCompat()) {
                if (waiting.isActive) waiting.resume(it)
            }
        }

    private fun sources(manager: LocationManager): List<String> = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
    }.filter { LocationManagerCompat.hasProvider(manager, it) && manager.isProviderEnabled(it) }

    private fun Context.mainExecutorCompat() = androidx.core.content.ContextCompat.getMainExecutor(this)

    private fun manager(context: Context) = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    /** Rounded to about a kilometre. The times do not need more, and nothing finer is stored. */
    private val Location.place: Place get() = Place(round(latitude), round(longitude))

    private fun round(degrees: Double) = (degrees * 100).roundToInt() / 100.0
}
