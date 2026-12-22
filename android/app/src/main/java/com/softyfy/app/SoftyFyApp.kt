package com.softyfy.app

import android.app.Application

class SoftyFyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Heavy objects are created lazily by repositories and PlaybackService.
    }
}
