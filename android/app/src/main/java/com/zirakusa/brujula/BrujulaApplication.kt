package com.zirakusa.brujula

import android.app.Application
import android.content.Context
import com.zirakusa.brujula.sensors.BarometerSensor
import com.zirakusa.brujula.sensors.CompassSensor
import com.zirakusa.brujula.sensors.LocationWatcher

/** One compass, one barometer and one location for the whole app: the screen and Arka's tools share them. */
class BrujulaApplication : Application() {
    val compass by lazy { CompassSensor(this) }
    val barometer by lazy { BarometerSensor(this) }
    val location by lazy { LocationWatcher(this) }

    companion object {
        fun of(context: Context) = context.applicationContext as BrujulaApplication
    }
}
