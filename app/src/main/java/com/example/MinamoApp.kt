package com.example

import android.app.Application
import com.example.system.ImageGcWorker
import com.example.system.ReminderReceiver

class MinamoApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    ReminderReceiver.ensureChannel(this)
    ImageGcWorker.schedulePeriodic(this)
  }
}
