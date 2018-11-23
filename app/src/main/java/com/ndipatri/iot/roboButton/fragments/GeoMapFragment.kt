package com.ndipatri.iot.roboButton.fragments

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.os.Bundle
import android.os.Handler
import com.google.android.material.snackbar.Snackbar
import com.google.android.gms.common.api.GoogleApiClient
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.places.Place
import com.google.android.gms.location.places.Places
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MarkerOptions
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.models.EddystoneBeacon
import com.ndipatri.iot.roboButton.utils.GeoFenceScanner
import com.ndipatri.iot.roboButton.utils.RoboLogger
import io.realm.Realm
import java.util.*


class GeoMapFragment : SupportMapFragment() {

    init {
        RBApplication.instance.graph.inject(this)
        requestMapView()
    }

    private val currentLocationZoomHandler = Handler()

    private var googleApiClient: GoogleApiClient? = null

    private var googleMap: GoogleMap? = null

    private var currentGeoFencePlaces: MutableSet<Place> = HashSet()

    private var realm = Realm.getDefaultInstance()

    override fun onAttach(context: Context) {
        super.onAttach(context)

        googleApiClient = connectToGoogleAPIClient()
    }

    override fun onResume() {
        super.onResume()

        // If we're not actively showing geo location, let's do it
        // again now...
        googleApiClient?.let {
            if (it.isConnected) {
                zoomToAndPopulateGeoFences(it)
            }
        }

        Snackbar.make(view!!, getString(R.string.scanning_for_nearby_buttons), Snackbar.LENGTH_LONG).show()
    }

    override fun onPause() {
        super.onPause()

        googleApiClient?.disconnect()

        currentLocationZoomHandler.removeCallbacks(zoomAndTrackCurrentLocationRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()

        realm.close()
    }

    private val zoomAndTrackCurrentLocationRunnable = Runnable {
        // Now we zoom in to current location ...
        this@GeoMapFragment.zoomToAndTrackCurrentLocation()
    }

    private fun connectToGoogleAPIClient() : GoogleApiClient {
        var googleApiClient = GoogleApiClient.Builder(activity!!)
                .addConnectionCallbacks(object : GoogleApiClient.ConnectionCallbacks {
                    override fun onConnected(bundle: Bundle?) {
                        LOG.d("GoogleClient connection successful.")

                        zoomToAndPopulateGeoFences(googleApiClient!!)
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

    // Register for changes to what beacons have been 'geo located' with a placeId.
    private fun zoomToAndPopulateGeoFences(googleApiClient: GoogleApiClient) {

        LOG.d("Updating map with current geoFences ...")

        // First consider all geoLocated beacons ...
        val geoLocatedBeacons = EddystoneBeacon.getGeoLocatedBeacons(realm)
        val placeIdSet = HashSet<String>()
        for (geoLocatedBeacon in geoLocatedBeacons) {
            geoLocatedBeacon.placeId?.let {
                placeIdSet.add(it)
            }
        }

        if (!placeIdSet.isEmpty() && placeIdSet.size > 1) {
            Places.GeoDataApi.getPlaceById(googleApiClient, *placeIdSet.toTypedArray()).setResultCallback { places ->

                // First we create a large region containing all geobeacon locations ...
                val boundsBuilder = LatLngBounds.Builder()

                LOG.d("Building bounds for all geo-located beacons ...")
                // we now have meta-data associated with these places...
                for (place in places) {
                    LOG.d("Including place '$place'.")
                    currentGeoFencePlaces.add(place)
                    boundsBuilder.include(place.latLng)

                    googleMap!!.addCircle(CircleOptions()
                            .center(place.latLng)
                            .radius(GeoFenceScanner.GEO_FENCE_RADIUS_METERS.toDouble())
                            .strokeWidth(2f)
                            .strokeColor(context!!.getColor(R.color.red))
                            .fillColor(context!!.getColor(R.color.light_blue_70))
                            .clickable(false))
                }
                val bounds = boundsBuilder.build()

                // First we zoom down map to include all our geo beacons
                googleMap!!.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100))

                currentLocationZoomHandler.postDelayed(zoomAndTrackCurrentLocationRunnable, 5000)
            }
        } else {
            zoomToAndTrackCurrentLocation()
        }
    }

    // It is assumed this fragment will not be resumed
    // unless this permission has already been obtained
    // from user.
    @SuppressLint("MissingPermission")
    private fun requestMapView() {

        // wait for map to become ready ...
        getMapAsync { googleMap ->
            this.googleMap = googleMap

            googleMap.isMyLocationEnabled = true
            googleMap.uiSettings.isMyLocationButtonEnabled = true
            googleMap.uiSettings.isScrollGesturesEnabled = true
        }
    }

    // It is assumed this fragment will not be resumed
    // unless this permission has already been obtained
    // from user.
    @SuppressLint("MissingPermission")
    protected fun zoomToAndTrackCurrentLocation() {

        LocationServices.FusedLocationApi.getLastLocation(googleApiClient)?.apply {
            LOG.d("First using last known location: " + this)
            updateCurrentLocationOnMap(this)
        }

        LocationServices.FusedLocationApi.requestLocationUpdates(googleApiClient, renderLocationRequest()) { location ->
            LOG.d("Building bounds for all geo-located beacons ...")
            updateCurrentLocationOnMap(location)
        }
        LOG.d("Registered for location updates.")
    }

    private fun updateCurrentLocationOnMap(location: Location) {

        LOG.d("Location update received.")
        val currentLatLng = LatLng(location.latitude, location.longitude)

        googleMap?.animateCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, 15.0f))
        googleMap?.addMarker(MarkerOptions().position(currentLatLng))

        // Set the map type back to normal.
        googleMap?.mapType = GoogleMap.MAP_TYPE_NORMAL
    }

    private fun renderLocationRequest(): LocationRequest {
        val locationRequest = LocationRequest()
        locationRequest.interval = 10000
        locationRequest.fastestInterval = 5000
        locationRequest.priority = LocationRequest.PRIORITY_HIGH_ACCURACY

        return locationRequest
    }

    companion object {
        private val LOG = RoboLogger(GeoMapFragment::class.java)
    }
}
