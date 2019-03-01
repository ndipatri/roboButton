package com.ndipatri.iot.roboButton.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.appindexing.FirebaseAppIndex
import com.ndipatri.iot.roboButton.services.AppIndexingUpdateService

class AppIndexingUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        // Schedule the job to be run in the background.
        AppIndexingUpdateService.enqueueWork(context)
    }
}