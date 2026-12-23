package com.zirakusa.brujula.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import com.zirakusa.brujula.data.HeadingAxis
import com.zirakusa.brujula.data.HeadingFilter

/**
 * Turning for «Giro»: the rotation vector WITHOUT magnetometer (gyroscope and accelerometer), so the metal of a gym does
 * not move it. It has no north, only how much has been turned. On only while a turn is being measured.
 */
class TurnSensor(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
    val available get() = sensor != null

    var displayRotation: () -> Int = { Surface.ROTATION_0 }
    private var onDirection: (Float) -> Unit = {}
    private val axis = HeadingAxis()
    private val filter = HeadingFilter()
    private val matrix = FloatArray(9)
    private val screen = FloatArray(9)

    fun start(listener: (Float) -> Unit) {
        stop()
        onDirection = listener; axis.reset(); filter.reset()
        sensor?.let { manager?.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() { manager?.unregisterListener(this); onDirection = {} }

    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        CompassSensor.remap(matrix, screen, displayRotation())
        onDirection(filter.update(axis.update(screen, event.timestamp), event.timestamp))
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
