package com.ndipatri.iot.roboButton.services

import android.app.slice.SliceProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.JobIntentService
import com.google.firebase.appindexing.FirebaseAppIndex
import com.google.firebase.appindexing.Indexable
import com.google.firebase.appindexing.builders.Indexables
import com.ndipatri.iot.roboButton.slices.RoboSliceProvider
import com.ndipatri.iot.roboButton.utils.RoboLogger


class AppIndexingUpdateService : JobIntentService() {

    override fun onHandleWork(intent: Intent) {
        // For now we have a single Indexible Action

        // NJD TODO - create actions based on specific buttons for this user.
        Log.d("Indexing 'toggle buttons")

	       var indexable = Indexable.Builder()
                            .setUrl(Uri.parse("http://ndipatri.github.io/allbuttons").toString())
                            .setName("toggle all buttons")
                            .setMetadata(Indexable.Metadata.Builder()
                                .setSliceUri(RoboSliceProvider.ALL_BUTTONS_URI))
                            .build()

        var task = FirebaseAppIndex.getInstance().update(indexable)

        task.addOnSuccessListener {
            Log.d("App Indexing API: Successfully added note to index")
        }

        task.addOnFailureListener { exception ->
            Log.e("App Indexing API: Failed to add note to index. " + exception.message)
        }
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
