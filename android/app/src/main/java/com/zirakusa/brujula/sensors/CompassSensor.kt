package com.zirakusa.brujula.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.zirakusa.brujula.data.Accuracy
import com.zirakusa.brujula.data.Heading
import com.zirakusa.brujula.data.HeadingAxis
import com.zirakusa.brujula.data.HeadingFilter
import com.zirakusa.brujula.data.Tilt
import com.zirakusa.brujula.data.VectorFilter

/**
 * The phone's heading: the rotation vector sensor when there is one (the phone fuses gyroscope, accelerometer and
 * magnetometer), else accelerometer + magnetometer. Turned for the screen's rotation, read flat or upright ([HeadingAxis])
 * and smoothed by time with [HeadingFilter], at the pace meant for games (about 50 readings a second).
 * The magnetometer's accuracy says when to calibrate. It only listens while someone uses it ([start]/[stop]).
 */
class CompassSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val rotationVector = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val accelerometer = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer = manager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    /** False on phones without a magnetometer: no compass at all. */
    val available get() = magnetometer != null && (rotationVector != null || accelerometer != null)
    /** The level only needs this: it works on phones without a magnetometer too. */
    val hasAccelerometer get() = accelerometer != null
    val source get() = if (rotationVector != null) "rotation_vector" else "accelerometer_magnetometer"

    /** The screen's rotation (Surface.ROTATION_*), read on every reading; the activity sets it. */
    var displayRotation: () -> Int = { Surface.ROTATION_0 }
    var onHeading: (Heading) -> Unit = {}
    var onAccuracy: (Accuracy) -> Unit = {}
    /** The whole rotation (phone axes to east, north, up; by rows) and its time, for «Giro» on phones without its own sensor. */
    var onRotation: ((FloatArray, Long) -> Unit)? = null
    /** The raw magnetic field (µT, phone axes), for «Calibrar». */
    var onField: (Float, Float, Float) -> Unit = { _, _, _ -> }
    /** Where «up» points in the screen's axes, for the level (the heading's fused reading, else the accelerometer alone). */
    var onTilt: (Tilt) -> Unit = {}

    @Volatile var latest: Heading? = null; private set
    @Volatile var latestAt = 0L; private set
    @Volatile var latestTilt: Tilt? = null; private set
    @Volatile var latestTiltAt = 0L; private set
    @Volatile var accuracy = Accuracy.UNRELIABLE; private set
    val running get() = synchronized(users) { users.isNotEmpty() }

    private val users = mutableSetOf<Any>()
    private val filter = HeadingFilter()
    private val axis = HeadingAxis()
    private val gravity = VectorFilter(0.1)
    // The needle of phones without a rotation vector: a longer average here would drag behind the turn.
    private val field = VectorFilter(0.02)
    /** When the fused reading last gave the tilt; the accelerometer only gives it while there is none. */
    private var fusedTiltAt = 0L
    private val matrix = FloatArray(9)
    private val remapped = FloatArray(9)

    fun start(user: Any) = synchronized(users) {
        if (!users.add(user) || users.size > 1 || manager == null) return@synchronized
        filter.reset(); axis.reset(); gravity.reset(); field.reset(); fusedTiltAt = 0L
        magnetometer?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (magnetometer != null) rotationVector?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        // Always heard when present: the level (and, without a rotation vector, the heading).
        accelerometer?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop(user: Any) = synchronized(users) {
        if (users.remove(user) && users.isEmpty()) manager?.unregisterListener(this)
    }

    override fun onAccuracyChanged(sensor: Sensor, status: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) noteAccuracy(status)
    }

    /** Some phones only tell the accuracy inside the readings, so both ways are heard. */
    private fun noteAccuracy(status: Int) {
        val next = Accuracy.fromStatus(status)
        if (next != accuracy) { accuracy = next; onAccuracy(next) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> SensorManager.getRotationMatrixFromVector(matrix, event.values)
            Sensor.TYPE_ACCELEROMETER -> {
                val g = gravity.update(event.values, event.timestamp)
                if (event.timestamp - fusedTiltAt > FUSED_NS) publishTilt(Tilt.fromDevice(g[0], g[1], g[2], quarterTurns()))
                if (magnetometer == null || rotationVector != null || !fused()) return
            }
            // With a rotation vector the magnetometer is only heard for its accuracy.
            Sensor.TYPE_MAGNETIC_FIELD -> {
                noteAccuracy(event.accuracy); onField(event.values[0], event.values[1], event.values[2])
                field.update(event.values, event.timestamp)
                if (rotationVector != null || !fused()) return
            }
            else -> return
        }
        publish(event.timestamp)
        // The gyroscope is in this one: the tilt keeps up with the hand and running does not shake it.
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            fusedTiltAt = event.timestamp
            publishTilt(Tilt(remapped[6], remapped[7], remapped[8]))
        }
    }

    private fun fused() = gravity.ready && field.ready && SensorManager.getRotationMatrix(matrix, null, gravity.value, field.value)

    private fun publish(nanos: Long) {
        remap(matrix, remapped, displayRotation())
        val degrees = filter.update(axis.update(remapped), nanos)
        val heading = Heading(degrees, accuracy, rate = filter.rate, nanos = System.nanoTime())
        latest = heading; latestAt = System.currentTimeMillis()
        onHeading(heading)
        onRotation?.invoke(matrix, nanos)
    }

    private fun publishTilt(tilt: Tilt) { latestTilt = tilt; latestTiltAt = System.currentTimeMillis(); onTilt(tilt) }

    private fun quarterTurns() = when (displayRotation()) {
        Surface.ROTATION_90 -> 1; Surface.ROTATION_180 -> 2; Surface.ROTATION_270 -> 3; else -> 0
    }

    companion object {
        /** Without a fused reading for this long, the accelerometer gives the tilt. */
        private const val FUSED_NS = 500_000_000L

        /** A device rotation matrix turned to the screen's axes for its rotation (Surface.ROTATION_*). */
        fun remap(matrix: FloatArray, out: FloatArray, rotation: Int) {
            val (x, y) = when (rotation) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(matrix, x, y, out)
        }
    }
}
