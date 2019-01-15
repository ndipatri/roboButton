package com.ndipatri.iot.roboButton.slices

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ProviderInfo
import android.net.Uri
import androidx.core.graphics.drawable.IconCompat
import androidx.slice.Slice
import androidx.slice.SliceProvider
import androidx.slice.builders.*
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.activities.MainActivity
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.services.SystemStateService
import io.realm.Realm
import io.realm.RealmResults

class RoboSliceProvider : SliceProvider() {

    /**
     * Instantiate any required objects. Return true if the provider was successfully created,
     * false otherwise.
     */
    override fun onCreateSliceProvider(): Boolean {
        return true
    }

    /**
     * Converts URL to content URI (i.e. content://com.ndipatri.iot.roboButton...)
     */
    override fun onMapIntentToUri(intent: Intent?): Uri {

        // Note: implementing this is only required if you plan on catching URL requests.
        // This is an example solution.
        var uriBuilder: Uri.Builder = Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT)
        if (intent == null) return uriBuilder.build()
        val data = intent.data
        if (data != null && data.path != null) {
            val path = data.path.replace("/hello", "")
            uriBuilder = uriBuilder.path(path)
        }
        val context = context
        if (context != null) {
            uriBuilder = uriBuilder.authority(context.packageName)
        }
        return uriBuilder.build()
    }

    /**
     * Construct the Slice and bind data if available.
     */
    override fun onBindSlice(sliceUri: Uri): Slice? {

        val context = context ?: return null

        Realm.init(context)
        Realm.setDefaultConfiguration(RBApplication.realmConfiguration)

        var realm = Realm.getDefaultInstance()

        var connectedButtons = realm.copyFromRealm(Button.getAllConnectedButtons(realm))
        //var connectedButtons: List<Button>? = null

        return when(sliceUri.path) {

            "/hello" -> createMainActivitySlice(sliceUri, connectedButtons)

            else -> createUnknownURISlice(sliceUri)
        }
    }

    private fun createUnknownURISlice(sliceUri: Uri): Slice? {
        // Error: Path not found.
        return list(context, sliceUri, ListBuilder.INFINITY) {
                    row {
                        title = "URI not found."
                        primaryAction = createPrimaryAction()
                    }
                }
    }

    private fun createMainActivitySlice(sliceUri: Uri, connectedButtons: List<Button>?): Slice? {

        return list(context, sliceUri, ListBuilder.INFINITY) {
            row { title = "Hello World"
                  primaryAction = createPrimaryAction()
            }
        }

            /**
            if (connectedButtons.isEmpty()) {
                header {
                    title = "No connected Buttons at this time"
                }
            } else {
                header {
                    title = "Choose a Button to Toggle"
                }.let {

                    gridRow {

                        primaryAction = createPrimaryAction()

                        for (button in connectedButtons) {
                            val toggleIntent = Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION)
                            toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.id)

                            val togglePendingIntent = PendingIntent.getBroadcast(context, 123, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT)

                            cell {
                                addTitleText(button.name!!)
                                contentIntent = togglePendingIntent
                            }
                        }
                    }
                }
            }
        }
             **/
    }

    private fun createPrimaryAction(): SliceAction? {
        return SliceAction.create(
                    PendingIntent
                            .getActivity(context,
                              0,
                                         Intent(context, MainActivity::class.java), 0),
                    IconCompat.createWithResource(context, R.drawable.green_button),
                    ListBuilder.ICON_IMAGE,
                    "Open App")
    }

    /**
     * Slice has been pinned to external process. Subscribe to data source if necessary.
     */
    override fun onSlicePinned(sliceUri: Uri?) {
        // When data is received, call context.contentResolver.notifyChange(sliceUri, null) to
        // trigger RoboSliceProvider#onBindSlice(Uri) again.
    }

    /**
     * Unsubscribe from data source if necessary.
     */
    override fun onSliceUnpinned(sliceUri: Uri?) {
        // Remove any observers if necessary to avoid memory leaks.
    }
}
