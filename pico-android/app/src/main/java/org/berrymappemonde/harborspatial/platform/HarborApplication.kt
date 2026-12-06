package org.berrymappemonde.harborspatial.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import org.berrymappemonde.harborspatial.mainApp

class HarborApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
