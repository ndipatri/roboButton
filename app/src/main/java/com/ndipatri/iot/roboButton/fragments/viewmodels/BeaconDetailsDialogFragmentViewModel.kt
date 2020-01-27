package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.ndipatri.iot.googleproximity.GoogleProximity
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.models.RoboBeaconAttachment
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.rx2.await

/**
 * Notice this class imports nothing from 'android.widget': it implies no view technology
 */

open class BeaconDetailsDialogFragmentViewModel(context: Application, beaconHardwareAddress: String) : AndroidViewModel(context) {

    init {
        RBApplication.instance.graph.inject(this)

        initGeoAPIs(context)
    }

    protected val realm: Realm = Realm.getDefaultInstance()

    val detachedBeacon by lazy {
        EddystoneBeacon.getBeaconById(realm, beaconHardwareAddress)?.let {

            // We're now using this as a simple DTO.. not a DAO..
            realm.copyFromRealm(it)
        }
    }

    private lateinit var placesClient: PlacesClient

    override fun onCleared() {
        super.onCleared()

        realm.close()
    }

    fun lookupGooglePlace(placeId: String, placesFoundCallback: (Place)->Unit, placesErrorCallback: (Exception)->Unit) {

        LOG.d("Retrieving Place for id '$placeId.")

        placesClient.apply {

            var placeFields = listOf(Place.Field.ID, Place.Field.NAME)
            var request = FetchPlaceRequest.builder(placeId, placeFields).build()

            fetchPlace(request)
                    .addOnSuccessListener { result ->
                        val beaconPlace = result.place

                        placesFoundCallback(beaconPlace)
                    }

                    .addOnFailureListener { exception ->
                        placesErrorCallback(exception)
                    }
        }
    }

    fun updateBeacon(updatedBeacon: EddystoneBeacon,
                     successCallback: ()->Unit,
                     errorCallback: (Throwable)->Unit) {

        val updatedAttachment = RoboBeaconAttachment(updatedBeacon)

        // We want this to be a fire-and-forget.  We don't this call to be linked to this
        // ViewModel's life cycle. (e.g.we're not using viewModelScope)
        GlobalScope.launch {
            try {

                GoogleProximity.instance!!
                        .updateBeacon(updatedBeacon.advertiseId, updatedAttachment.attachment).await()

                successCallback()
            } catch (ex: Exception) {
                errorCallback(ex)
            }
        }
    }

    private fun initGeoAPIs(context: Context) {

        // Initialize Places.
        Places.initialize(context, context.getString(R.string.api_key_google))

        // Create a new Places client instance.
        placesClient = Places.createClient(context)
    }

    // We need to provide a custom Factory because our ViewModel needs to be passed in a MODE.
    class BeaconDetailsDialogFragmentViewModelFactory(var context: Context, var beaconHardwareAddress: String): ViewModelProvider.Factory {
        override fun <T : ViewModel?> create(modelClass: Class<T>): T {
            return BeaconDetailsDialogFragmentViewModel(context as Application, beaconHardwareAddress) as T
        }
    }

    companion object {
        private val LOG = RoboLogger(BeaconDetailsDialogFragmentViewModel::class.java)
    }
}