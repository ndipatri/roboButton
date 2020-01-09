package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import android.content.Context
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.FetchPlaceRequest
import com.google.android.libraries.places.api.net.PlacesClient
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.enums.MODE
import com.ndipatri.iot.roboButton.fragments.BeaconDetailsDialogFragment
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import com.ndipatri.iot.roboButton.views.show
import io.realm.Realm
import kotlinx.android.synthetic.main.dialog_beacon_details.view.*

/**
 * Notice this class imports nothing from 'android.widget': it implies no view technology
 */

open class BeaconDetailsDialogFragmentViewModel(context: Application, beaconHardwareAddress: String) : AndroidViewModel(context) {

    protected val realm: Realm = Realm.getDefaultInstance()

    val detachedBeacon by lazy {
        EddystoneBeacon.getBeaconById(realm, beaconHardwareAddress)?.apply {

            // We're now using this as a simple DTO.. not a DAO..
            realm.copyFromRealm(this)
        }
    }

    private lateinit var placesClient: PlacesClient

    init {
        RBApplication.instance.graph.inject(this)

        initGeoAPIs(context)
    }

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