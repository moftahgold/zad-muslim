package com.zadalmuslim.app.data

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.view.Surface
import android.view.WindowManager
import com.zadalmuslim.core.Place
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Which way the top of the screen points, in degrees from true north.
 *
 * Uses the best sensors the phone has: the fused rotation vector, or the magnetic field together
 * with gravity on older phones. A phone without a magnetometer has no compass at all.
 */
class Compass(private val context: Context, place: Place, private val onHeading: (heading: Float, trusted: Boolean) -> Unit) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation = FloatArray(9)
    private val turned = FloatArray(9)
    private val gravity = FloatArray(3)
    private val field = FloatArray(3)
    private var hasGravity = false
    private var hasField = false
    private var trusted = true
    private var east = 0f
    private var north = 0f
    private var fused = false

    /** Compasses point to the magnetic pole. Maps and the Qibla are measured from the true one. */
    private val declination = GeomagneticField(place.latitude.toFloat(), place.longitude.toFloat(), 0f, System.currentTimeMillis()).declination

    fun start(): Boolean {
        val magnet = manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) ?: return false
        val vector = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: manager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        if (vector != null) {
            fused = true
            // The magnetometer is listened to as well, because only it says when it needs calibrating.
            manager.registerListener(this, magnet, SensorManager.SENSOR_DELAY_UI)
            return manager.registerListener(this, vector, SensorManager.SENSOR_DELAY_GAME)
        }
        val down = manager.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return false
        return manager.registerListener(this, down, SensorManager.SENSOR_DELAY_GAME) &&
            manager.registerListener(this, magnet, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() = manager.unregisterListener(this)

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR, Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR -> {
                // Some phones send five values, which old versions of Android refuse.
                val values = if (event.values.size > 4) event.values.copyOf(4) else event.values
                SensorManager.getRotationMatrixFromVector(rotation, values)
                report(0.25f)
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val strength = sqrt(event.values[0] * event.values[0] + event.values[1] * event.values[1] + event.values[2] * event.values[2])
                // The Earth's field is 25 to 65 microtesla. More than that is a magnet or a car.
                trusted = event.accuracy > SensorManager.SENSOR_STATUS_ACCURACY_LOW && strength in 18f..90f
                blend(field, event.values, hasField)
                hasField = true
                if (!fused) fromFields()
            }
            Sensor.TYPE_GRAVITY, Sensor.TYPE_ACCELEROMETER -> {
                blend(gravity, event.values, hasGravity)
                hasGravity = true
                fromFields()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    private fun fromFields() {
        if (hasGravity && hasField && SensorManager.getRotationMatrix(rotation, null, gravity, field)) report(0.12f)
    }

    private fun blend(into: FloatArray, from: FloatArray, started: Boolean) {
        for (i in 0..2) into[i] = if (started) into[i] + 0.15f * (from[i] - into[i]) else from[i]
    }

    private fun report(ease: Float) {
        val magnetic = heading(rotation, turned, screenRotation())
        val angle = Math.toRadians((magnetic + declination).toDouble())
        // Averaged as a direction and not as a number, or the needle would spin around at north.
        if (east == 0f && north == 0f) {
            east = sin(angle).toFloat()
            north = cos(angle).toFloat()
        } else {
            east += ease * (sin(angle).toFloat() - east)
            north += ease * (cos(angle).toFloat() - north)
        }
        onHeading(((Math.toDegrees(atan2(east, north).toDouble()) + 360) % 360).toFloat(), trusted)
    }

    private fun screenRotation(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                context.display.rotation
            } catch (_: UnsupportedOperationException) {
                Surface.ROTATION_0
            }
        } else {
            @Suppress("DEPRECATION")
            (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        }

    companion object {
        fun exists(context: Context): Boolean =
            (context.getSystemService(Context.SENSOR_SERVICE) as SensorManager).getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null

        /** From a rotation matrix. Works lying flat on a hand and held upright like a camera. */
        internal fun heading(rotation: FloatArray, turned: FloatArray, screen: Int): Float {
            val (x, y) = when (screen) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(rotation, x, y, turned)
            // The columns are the axes of the screen in the world: the second its top, the third the way it faces.
            val upright = abs(turned[8]) < 0.35f
            val eastward = if (upright) -turned[2] else turned[1]
            val northward = if (upright) -turned[5] else turned[4]
            return ((Math.toDegrees(atan2(eastward, northward).toDouble()) + 360) % 360).toFloat()
        }
    }
}
