package com.ndipatri.iot.roboButton.services

import android.content.Context
import android.content.Intent
import androidx.core.app.JobIntentService
import com.google.firebase.appindexing.FirebaseAppIndex
import com.google.firebase.appindexing.builders.Indexables
import com.ndipatri.iot.roboButton.slices.RoboSliceProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger

class AppIndexingUpdateService : JobIntentService() {

    override fun onHandleWork(intent: Intent) {
        // For now we have a single Indexible Action

        // NJD TODO - create actions based on specific buttons for this user.
        Log.d("Indexing 'toggle buttons")

        var task = FirebaseAppIndex.getInstance().update(Indexables.newSimple("toggle buttons", RoboSliceProvider.ALL_BUTTONS_URI.toString()))

        Log.d("Indexing 'toggle buttons'.  Status is ${task.isSuccessful}.")
    }

    companion object {

        private val Log = RoboLogger(AppIndexingUpdateService::class.java)

        // Job-ID must be unique across your whole app.
        private const val UNIQUE_JOB_ID = 999

        fun enqueueWork(context: Context) {
            JobIntentService.enqueueWork(context, AppIndexingUpdateService::class.java, UNIQUE_JOB_ID, Intent())
        }
    }
}
