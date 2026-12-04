package com.travja.tactus

import android.app.Application
import com.travja.tactus.playback.MetronomeController

class TactusApp : Application() {
    lateinit var controller: MetronomeController
        private set

    override fun onCreate() {
        super.onCreate()
        controller = MetronomeController(this)
    }
}
