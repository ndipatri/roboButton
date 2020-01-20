package com.ndipatri.iot.roboButton.utils

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import com.cantrowitz.rxbroadcast.RxBroadcast
import com.google.android.gms.location.*
import com.google.android.gms.location.Geofence.*
import com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_DWELL
import com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_ENTER
import com.google.android.libraries.places.api.Places
import com.google.android.libraries.places.api.Places.createClient
import com.google.android.libraries.places.api.model.Place
import com.google.android.libraries.places.api.net.*
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import io.reactivex.disposables.Disposable
import io.realm.Realm
import io.realm.RealmResults
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.channels.BroadcastChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.util.*


class GeoFenceScanner(protected var context: Context) {

    private val realm: Realm = Realm.getDefaultInstance()

    init {
        initGeo()
    }

    private var geoFencePendingIntent: PendingIntent? = null

    private var locationUpdateDisposable: Disposable? = null

    @ExperimentalCoroutinesApi
    private val geoLocationChannel = BroadcastChannel<Boolean>(1)

    private var geoLocatedBeacons: RealmResults<EddystoneBeacon>? = null

    // All placeIds that are associated with our beacons.
    private var relevantPlaceIds: Set<String> = HashSet()

    private var nearBeacon = false

    private var placesClient: PlacesClient ? = null

    private var geoFencingClient: GeofencingClient? = null

    // only emit if change from previous value
    val geoLocationEvents: Flow<Boolean>
        get() = geoLocationChannel.asFlow().distinctUntilChanged()

    private fun checkForProximityToFence() {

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

    fun initGeo() {

        // Initialize Places.
        Places.initialize(context, context.getString(R.string.api_key_google))

        // Create a new Places client instance.
        placesClient = createClient(context)

        geoFencingClient = LocationServices.getGeofencingClient(context)

        geoLocatedBeacons = registerForGeoLocatedBeacons()
        locationUpdateDisposable = registerForLocationUpdateBroadcast()

        checkForProximityToFence()
    }

    private fun updateGeoFences(newPlaceIdSet: Set<String>) {

        LOG.d("Current fence status: '$nearBeacon'.")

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

                    LOG.d("Getting info for PlaceId: '$placeId'.")

                    FetchPlaceRequest.newInstance(placeId,
                            listOf(Place.Field.LAT_LNG,
                                    Place.Field.ID,
                                    Place.Field.NAME)
                    )
                    .apply {
                        placesClient!!.fetchPlace(this).addOnCompleteListener {
                            if (it.isSuccessful) {
                                var place = (it.result as FetchPlaceResponse).place

                                // we now have meta-data associated with this place ...
                                LOG.d("GeoFence: " + place.name + "  with id '$place.id'.")
                                geoFenceList.add(renderGeoFence(place))
                            } else  {
                                //LOG.d("Failed to retrieve place ${it.result.toString()} ")
                                LOG.d("Failed to retrieve place...")
                            }
                        }
                    }

                    if (!geoFenceList.isEmpty()) {
                        val geoFencingRequest = generateGeoFencingRequest(geoFenceList)

                        geoFencingClient?.apply {
                            removeGeofences(geofencePendingIntent)
                            addGeofences(geoFencingRequest, geofencePendingIntent).run {
                                LOG.d("Geofence registration result: " + result)
                            }
                        }
                    }
                }
            } else {
                geoFencingClient?.removeGeofences(geofencePendingIntent)
            }
        } else {
            LOG.d("Fence source data has not changed.  Ignoring.")
        }
    }

    private fun generateGeoFencingRequest(geoFenceList: List<Geofence>): GeofencingRequest {
        return GeofencingRequest.Builder().apply {
            setInitialTrigger(INITIAL_TRIGGER_DWELL or INITIAL_TRIGGER_ENTER)
            addGeofences(geoFenceList)
        }.build()
    }

    private fun renderGeoFence(place: Place): Geofence {

        return Builder()
                .setCircularRegion(
                        place.latLng!!.latitude,
                        place.latLng!!.longitude,
                        GEO_FENCE_RADIUS_METERS.toFloat()
                )
                .setExpirationDuration(NEVER_EXPIRE)
                // this has impact on battery i believe

                .setTransitionTypes(GEOFENCE_TRANSITION_ENTER or GEOFENCE_TRANSITION_EXIT or GEOFENCE_TRANSITION_DWELL)
                .setLoiteringDelay(GEO_FENCE_LOITERING_DELAY_MILLIS)
                .setRequestId(place.id)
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
