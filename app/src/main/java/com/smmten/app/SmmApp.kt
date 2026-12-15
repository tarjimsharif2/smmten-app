package com.smmten.app

import android.app.Application

class SmmApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Ui.initTheme(this)
        Panel.restore(this)
        PushService.ensureChannel(this)
    }
}
