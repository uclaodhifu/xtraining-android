package com.kaigreen.xtraining

import android.app.Application
import com.kaigreen.xtraining.service.RestTimerService

class XTrainingApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RestTimerService.ensureChannels(this)
    }
}
