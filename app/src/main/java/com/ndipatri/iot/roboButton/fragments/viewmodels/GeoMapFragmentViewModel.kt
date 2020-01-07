package com.ndipatri.iot.roboButton.fragments.viewmodels

import android.app.Application
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.MutableLiveData
import com.google.android.gms.common.api.GoogleApiClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.places.PlaceBuffer
import com.google.android.gms.location.places.Places
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import io.realm.RealmResults
import java.util.*

open class GeoMapFragmentViewModel(context: Application) : AndroidViewModel(context) {

    var googleApiClient: GoogleApiClient? = null

    var buttonsAreNearby = MutableLiveData<Boolean>()

    private val realm: Realm = Realm.getDefaultInstance()

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private lateinit var nearbyButtons: RealmResults<Button>

    init {
        LOG.d("Creating GeoMapFragmentViewModel.")

        RBApplication.instance.graph.inject(this)
    }

    fun initialize(googleClientConnectedCallback: () -> Unit) {

        googleApiClient?.disconnect()

        googleApiClient = connectToGoogleAPIClient(googleClientConnectedCallback)

        registerForNearbyButtons()
    }

    private fun connectToGoogleAPIClient(googleClientConnectedCallback: () -> Unit): GoogleApiClient {
        var googleApiClient = GoogleApiClient.Builder(getApplication())
                .addConnectionCallbacks(object : GoogleApiClient.ConnectionCallbacks {
                    override fun onConnected(bundle: Bundle?) {
                        LOG.d("GoogleClient connection successful.")

                        googleClientConnectedCallback()

                        //zoomToAndPopulateGeoFences(googleApiClient!!)
                    }

                    override fun onConnectionSuspended(i: Int) {
                        // The connection to Google Play services was lost for some reason. We call connect() to
                        // attempt to re-establish the connection.
                        LOG.d("GoogleClient connection suspended")
                        googleApiClient?.connect()
                    }
                })
                .addOnConnectionFailedListener { connectionResult -> LOG.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.errorCode) }
                .addApi(LocationServices.API)
                .addApi(Places.GEO_DATA_API)
                .addApi(Places.PLACE_DETECTION_API)
                .build()

        googleApiClient.connect()

        return googleApiClient
    }

    private fun registerForNearbyButtons() {
        nearbyButtons = Button.getAllNearbyButtons(realm).apply {
            addChangeListener { nearbyButtons ->
                LOG.d("NearbyButtons list updated...($nearbyButtons).")

                buttonsAreNearby.value = nearbyButtons.isNotEmpty()
            }
        }
    }

    fun getGeoLocatedBeaconPlaces(placeBufferCallback: (placeBuffer: PlaceBuffer?) -> Unit) {

        LOG.d("Updating map with current geoFences ...")

        // First consider all geoLocated beacons ...
        val geoLocatedBeacons = EddystoneBeacon.getGeoLocatedBeacons(realm)
        val placeIdSet = HashSet<String>()
        for (geoLocatedBeacon in geoLocatedBeacons) {
            geoLocatedBeacon.placeId?.let {
                placeIdSet.add(it)
            }
        }

        if (placeIdSet.isNotEmpty() && placeIdSet.size > 1) {
            Places.GeoDataApi.getPlaceById(googleApiClient!!, *placeIdSet.toTypedArray()).setResultCallback { places ->
                LOG.d("One or more Places identified.")
                placeBufferCallback(places)
            }
        } else {
            LOG.d("No Places identified.")
            placeBufferCallback(null)
        }
    }

    override fun onCleared() {
        super.onCleared()

        nearbyButtons.removeAllChangeListeners()
        googleApiClient?.disconnect()

        realm.close()
    }

    companion object {
        private val LOG = RoboLogger(GeoMapFragmentViewModel::class.java)

    }
}