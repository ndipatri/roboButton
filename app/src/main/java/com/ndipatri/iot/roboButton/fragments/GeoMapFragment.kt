package com.ndipatri.iot.roboButton.fragments

import android.annotation.SuppressLint
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProviders
import androidx.navigation.fragment.findNavController
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.places.Place
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.CircleOptions
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.snackbar.Snackbar
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.fragments.viewmodels.GeoMapFragmentViewModel
import com.ndipatri.iot.roboButton.utils.GeoFenceScanner
import com.ndipatri.iot.roboButton.utils.RoboLogger

class GeoMapFragment : SupportMapFragment() {

    init {
        requestMapView()
    }

    lateinit var viewModel: GeoMapFragmentViewModel

    private val currentLocationZoomHandler = Handler()

    private var googleMap: GoogleMap? = null

    private var currentGeoFencePlaces: MutableSet<Place> = HashSet()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        LOG.d("onCreate()")

        // This manages all Activity state.. both storage of state and transitions from one state
        // to another
        viewModel = ViewModelProviders.of(this).get(GeoMapFragmentViewModel::class.java)
    }

    override fun onCreateView(p0: LayoutInflater, p1: ViewGroup?, p2: Bundle?): View? {
        return super.onCreateView(p0, p1, p2)

        LOG.d("onCreateView()")
    }

    override fun onResume() {
        super.onResume()

        viewModel.initialize {
            // If we're not actively showing geo location, let's do it
            // again now...
            zoomToAndPopulateGeoFences()
        }

        LOG.d("onResume()")

        Snackbar.make(view!!, getString(R.string.scanning_for_nearby_buttons), Snackbar.LENGTH_LONG).show()

        registerForNearbyButtons()
    }

    override fun onPause() {
        super.onPause()

        LOG.d("onPause()")

        currentLocationZoomHandler.removeCallbacks(zoomAndTrackCurrentLocationRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()

        LOG.d("onDestroy()")
    }

    private fun registerForNearbyButtons() {
        viewModel.buttonsAreNearby.observe(this, Observer<Boolean> { buttonsAreNearby ->
            if (buttonsAreNearby) {
                try {
                    LOG.d("Navigating to NearbyButtons Fragment...")
                    findNavController().navigate(R.id.nearbyButtonsAction)
                } catch (e: IllegalArgumentException) {
                    LOG.d("Double tap detected.")
                }
            }
        })
    }

    private val zoomAndTrackCurrentLocationRunnable = Runnable {
        // Now we zoom in to current location ...
        zoomToAndTrackCurrentLocation()
    }

    // Register for changes to what beacons have been 'geo located' with a placeId.
    private fun zoomToAndPopulateGeoFences() {

        LOG.d("Updating map with current geoFences ...")
        viewModel.getGeoLocatedBeaconPlaces { placeBuffer ->

            placeBuffer?.let {

                // First we create a large region containing all geobeacon locations ...
                val boundsBuilder = LatLngBounds.Builder()

                LOG.d("Building bounds for all geo-located beacons ...")
                // we now have meta-data associated with these places...
                for (place in it) {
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
            } ?: zoomToAndTrackCurrentLocation()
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

        LocationServices.FusedLocationApi.getLastLocation(viewModel.googleApiClient)?.apply {
            LOG.d("First using last known location: " + this)
            updateCurrentLocationOnMap(this)
        }

        LocationServices.FusedLocationApi.requestLocationUpdates(viewModel.googleApiClient, renderLocationRequest()) { location ->
            LOG.d("LocationUpdate(): Building bounds for all geo-located beacons ...")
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
