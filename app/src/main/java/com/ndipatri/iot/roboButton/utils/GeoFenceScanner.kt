package com.ndipatri.iot.roboButton.utils

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.core.app.ActivityCompat
import com.cantrowitz.rxbroadcast.RxBroadcast
import com.google.android.gms.common.api.GoogleApiClient
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.Geofence.*
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_DWELL
import com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_ENTER
import com.google.android.gms.location.LocationServices
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.Places.createClient
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.*
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import io.reactivex.disposables.Disposable
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.BroadcastChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.*


class GeoFenceScanner(protected var context: Context) {

    init {
        createLocationServicesAPIConnection()
    }

    private var googleApiClient: GoogleApiClient? = null

    private var geoFencePendingIntent: PendingIntent? = null

    private var locationUpdateDisposable: Disposable? = null

    private val geoLocationChannel = BroadcastChannel<Boolean>(1)

    private val realm: Realm = Realm.getDefaultInstance()

    private var geoLocatedBeacons: RealmResults<EddystoneBeacon>? = null

    // All placeIds that are associated with our beacons.
    private var relevantPlaceIds: Set<String> = HashSet()

    private var nearBeacon = false

    private var placesClient: PlacesClient ? = null

    // only emit if change from previous value
    val geoLocationEvents: Flow<Boolean>
        get() = geoLocationChannel.asFlow().distinctUntilChanged()

    fun reconnect() {
        if (null != googleApiClient) {
            LOG.d("Reconnecting to GoogleAPI client...")
            googleApiClient!!.disconnect()
            googleApiClient!!.connect()
        }
    }

    fun checkForProximityToFence() {

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            LOG.d("The GeoLocation feature will not work as we've not received proper user permission.")

            return
        }

        // don't want these to change while we are iterating through them...
        val localGeoLocatedBeacons = ArrayList(geoLocatedBeacons)
        if (!localGeoLocatedBeacons?.isEmpty()) {
            val placeIds = ArrayList<String>()
            for (geoLocatedBeacon in localGeoLocatedBeacons) {
                val placeId = geoLocatedBeacon.placeId
                if (placeId != null) {
                    placeIds.add(placeId)
                }
            }

            LOG.d("Requesting proximity to PlaceIds: " + placeIds)

            FindCurrentPlaceRequest.newInstance(
                listOf(com.google.android.libraries.places.api.model.Place.Field.ID)
            )
            .apply {
                placesClient!!.findCurrentPlace(this).addOnCompleteListener {
                    if (it.isSuccessful) {

                        var result = it.result as FindCurrentPlaceResponse
                        LOG.d("Calculating likelihood of nearby beacon...(likelihoods=${result.placeLikelihoods}).")

                        // if only one returned likelihood, we can assume it's nearby
                        var currentNearBeacon = result.placeLikelihoods.size == 1

                        if (!currentNearBeacon) {
                            // instead we need to compare the values...

                            for (likelihood in result.placeLikelihoods) {
                                // if it's remotely close, we'll take it.
                                LOG.d("Current Likelihood PlaceId: '" + likelihood.place.id + "' (" + likelihood.likelihood + ").")

                                if (likelihood.likelihood > 0.0f) {
                                    currentNearBeacon = true
                                    break
                                }
                            }
                        }

                        nearBeacon = currentNearBeacon

                        LOG.d("Beacon probably " + (if (nearBeacon) "is" else "is not") + " nearby.")

                        // the containing class, GeoFenceScanner is alive for the entire lifetime of this
                        // Android application
                        GlobalScope.launch {
                            geoLocationChannel.send(nearBeacon)
                        }
                    }
                }
            }
        }
    }

    // Reuse the PendingIntent if we already have it.
    private val geofencePendingIntent: PendingIntent?
        get() {
            if (geoFencePendingIntent != null) {
                return geoFencePendingIntent
            }

            val geoFenceIntent = Intent(GEOFENCE_UPDATE_INTENT_ACTION)
            geoFencePendingIntent = PendingIntent.getBroadcast(context, 0, geoFenceIntent, PendingIntent.FLAG_CANCEL_CURRENT)

            return geoFencePendingIntent
        }

    // Register for changes to what beacons have been 'geo located' with a placeId.
    private fun registerForGeoLocatedBeacons(): RealmResults<EddystoneBeacon> {

        val geoLocatedBeacons = EddystoneBeacon.getGeoLocatedBeacons(realm)
        geoLocatedBeacons.addChangeListener { updatedGeoLocatedBeacons -> processNewGeoLocatedBeaconUpdate(updatedGeoLocatedBeacons) }

        processNewGeoLocatedBeaconUpdate(geoLocatedBeacons)

        return geoLocatedBeacons
    }

    private fun processNewGeoLocatedBeaconUpdate(geoLocatedBeacons: RealmResults<EddystoneBeacon>) {
        LOG.d("GeoLocatedBeacons list updated...($geoLocatedBeacons).")

        val localGeoLocatedBeacons = ArrayList(geoLocatedBeacons)
        if (!localGeoLocatedBeacons?.isEmpty()) {
            val placeIds = HashSet<String>()
            for (geoLocatedBeacon in localGeoLocatedBeacons) {
                val placeId = geoLocatedBeacon.placeId
                if (placeId != null) {
                    placeIds.add(placeId)
                }
            }

            updateGeoFences(placeIds)
        }
    }

    private fun registerForLocationUpdateBroadcast(): Disposable {

        val filter = IntentFilter()
        filter.addAction(GEOFENCE_UPDATE_INTENT_ACTION)

        return RxBroadcast.fromBroadcast(context, filter).subscribe { intent ->

            val geofencingEvent = GeofencingEvent.fromIntent(intent)
            LOG.d("LocationUpdate received: '" + geofencingEvent.toString() + "'.")
            /**
             * Toast.makeText(context,
             * "LocationUpdate Received: " + geofencingEvent.toString(),
             * Toast.LENGTH_LONG).show();
             */

            if (geofencingEvent.hasError()) {
                LOG.e("Error receiving location update: '" + geofencingEvent.errorCode)
            } else {
                checkForProximityToFence()
            }
        }
    }

    protected fun createLocationServicesAPIConnection() {

        LOG.d("Starting Google API client...")
        googleApiClient = GoogleApiClient.Builder(context)
                .addConnectionCallbacks(object : GoogleApiClient.ConnectionCallbacks {
                    override fun onConnected(bundle: Bundle?) {
                        LOG.d("GoogleClient connection successful.")

                        geoLocatedBeacons = registerForGeoLocatedBeacons()
                        locationUpdateDisposable = registerForLocationUpdateBroadcast()
                        checkForProximityToFence()
                    }

                    override fun onConnectionSuspended(i: Int) {
                        // The connection to Google Play services was lost for some reason. We call connect() to
                        // attempt to re-establish the connection.
                        LOG.d("GoogleClient connection suspended")
                        googleApiClient!!.connect()
                    }
                })
                .addOnConnectionFailedListener { connectionResult -> LOG.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.errorCode) }
                .addApi(LocationServices.API)
                .build()
        googleApiClient!!.connect()

        // Initialize Places.
        Places.initialize(context, context.getString(R.string.api_key_google))

        // Create a new Places client instance.
        placesClient = createClient(context)
    }

    protected fun updateGeoFences(newPlaceIdSet: Set<String>) {

        LOG.d("Current fence status: '$nearBeacon'.")

        if (googleApiClient != null && googleApiClient?.isConnected == true) {
            LOG.d("Ignoring fence update as we're not yet connection to GoogleClient.")
            return
        }

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            LOG.d("Ignoring fence update as we've not yet received user permissions.")
            return
        }

        if (relevantPlaceIds != newPlaceIdSet) {

            LOG.d("Fence source data has changed.  Update geoFences ...")
            this.relevantPlaceIds = newPlaceIdSet

            if (!newPlaceIdSet.isEmpty()) {

                val geoFenceList = ArrayList<Geofence>()

                for (placeId in newPlaceIdSet) {

                    FetchPlaceRequest.newInstance(placeId,
                            listOf(com.google.android.libraries.places.api.model.Place.Field.LAT_LNG,
                                    com.google.android.libraries.places.api.model.Place.Field.NAME)
                    )
                    .apply {
                        placesClient!!.fetchPlace(this).addOnCompleteListener {
                            if (it.isSuccessful) {
                                var place = (it.result as FetchPlaceResponse).place

                                // we now have meta-data associated with this place ...
                                LOG.d("GeoFence: " + place.name + ".")
                                geoFenceList.add(renderGeoFence(place))
                            }
                        }
                    }

                    val geoFencingRequest = generateGeoFencingRequest(geoFenceList)

                    LocationServices.GeofencingApi
                            .removeGeofences(googleApiClient,
                                    geofencePendingIntent)

                    LocationServices.GeofencingApi
                            .addGeofences(googleApiClient,
                                    geoFencingRequest,
                                    geofencePendingIntent
                            ).setResultCallback { status -> LOG.d("Geofence registration result: " + status) }
                }
            } else {
                LocationServices.GeofencingApi
                        .removeGeofences(googleApiClient,
                                geofencePendingIntent)
            }
        } else {
            LOG.d("Fence source data has not changed.  Ignoring.")
        }
    }

    private fun generateGeoFencingRequest(geoFenceList: List<Geofence>): GeofencingRequest {
        val builder = GeofencingRequest.Builder()
        builder.setInitialTrigger(INITIAL_TRIGGER_DWELL or INITIAL_TRIGGER_ENTER)
        builder.addGeofences(geoFenceList)

        return builder.build()
    }

    private fun renderGeoFence(place: Place): Geofence {

        return Builder()
                .setRequestId(place.id)

                .setCircularRegion(
                        place.latLng!!.latitude,
                        place.latLng!!.longitude,
                        GEO_FENCE_RADIUS_METERS.toFloat()
                )
                .setExpirationDuration(NEVER_EXPIRE)
                // this has impact on battery i believe

                .setTransitionTypes(GEOFENCE_TRANSITION_ENTER or GEOFENCE_TRANSITION_EXIT or GEOFENCE_TRANSITION_DWELL)
                .setLoiteringDelay(GEO_FENCE_LOITERING_DELAY_MILLIS)
                .build()
    }

    companion object {

        val GEOFENCE_UPDATE_INTENT_ACTION = "com.ndipatri.iot.roboButton.intent.action.GEOFENCE_UPDATE"

        val GEO_FENCE_RADIUS_METERS = 300

        // NJD TODO - should be made longer once testing is complete
        val GEO_FENCE_LOITERING_DELAY_MILLIS = 30000

        private val LOG = RoboLogger(GeoFenceScanner::class.java)
    }
}
