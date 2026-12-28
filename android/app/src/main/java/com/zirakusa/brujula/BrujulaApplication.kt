package com.zirakusa.brujula

import android.app.Application
import android.content.Context
import com.zirakusa.brujula.data.AlignmentTracker
import com.zirakusa.brujula.data.TurnCounter
import com.zirakusa.brujula.geo.GeoDesk
import com.zirakusa.brujula.sensors.BarometerSensor
import com.zirakusa.brujula.sensors.CompassSensor
import com.zirakusa.brujula.sensors.LocationWatcher
import com.zirakusa.brujula.sensors.TurnSensor

/** One compass, one barometer and one location for the whole app: the screen and Arka's tools share them. */
class BrujulaApplication : Application() {
    val compass by lazy { CompassSensor(this) }
    val barometer by lazy { BarometerSensor(this) }
    val turnSensor by lazy { TurnSensor(this) }
    /** The count of «Giro»: the screen moves it, Arka only reads it. */
    val turns = TurnCounter()
    /** «Alineación»: the side the screen says, so Arka says the same one. */
    val alignment = AlignmentTracker()
    val location by lazy { LocationWatcher(this) }
    /** «Geología»: made (and its engine loaded) the first time the page opens, only where it runs ([GeoDesk.offered]). */
    val geo by lazy { GeoDesk(this) }

    companion object {
        fun of(context: Context) = context.applicationContext as BrujulaApplication
    }
}
