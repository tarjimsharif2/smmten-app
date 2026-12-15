package com.smmten.app

import android.app.Application

class SmmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PushService.ensureChannel(this)
    }
}
