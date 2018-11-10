package com.ndipatri.iot.roboButton.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ndipatri.iot.roboButton.services.SystemStateService
import com.ndipatri.iot.roboButton.utils.RoboLogger

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {

        Log.d("Starting MonitoringService ...")

        val serviceIntent = Intent(context, SystemStateService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            // In this version of Android, if your app isn't foregrounded, you must
            // start a service this way.
            context.startForegroundService(serviceIntent)
        } else {
            // The understanding is that this service will soon promote itself to foreground
            context.startService(serviceIntent)
        }
    }

    companion object {
        private val Log = RoboLogger(BootReceiver::class.java)
    }
}
