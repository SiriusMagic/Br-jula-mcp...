package com.zirakusa.brujula.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.zirakusa.brujula.data.Barometer

/**
 * The phone's barometer (pressure sensor, hPa), when it has one: many phones do not. No permission is needed. Smoothed a
 * little (the reading flickers by tenths); it only listens while someone uses it ([start]/[stop]), like [CompassSensor].
 */
class BarometerSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_PRESSURE)

    val available get() = sensor != null
    var onPressure: (Float) -> Unit = {}
    @Volatile var latest: Float? = null; private set
    @Volatile var latestAt = 0L; private set

    private val users = mutableSetOf<Any>()

    fun start(user: Any) = synchronized(users) {
        if (!users.add(user) || users.size > 1 || sensor == null) return@synchronized
        manager?.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
    }

    fun stop(user: Any) = synchronized(users) {
        if (users.remove(user) && users.isEmpty()) manager?.unregisterListener(this)
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit

    override fun onSensorChanged(event: SensorEvent) {
        val hpa = event.values.firstOrNull()?.takeIf(Barometer::valid) ?: return
        val now = System.currentTimeMillis()
        // Readings more than 5 s apart start afresh; otherwise a gentle low-pass.
        val next = latest?.takeIf { now - latestAt < 5_000 }?.let { it + 0.2f * (hpa - it) } ?: hpa
        latest = next; latestAt = now
        onPressure(next)
    }
}
