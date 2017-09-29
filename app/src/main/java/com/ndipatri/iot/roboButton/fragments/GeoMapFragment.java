package com.ndipatri.iot.roboButton.fragments;

import android.app.Activity;
import android.location.Location;
import android.os.Bundle;
import android.os.Handler;
import android.support.annotation.Nullable;
import android.support.design.widget.Snackbar;

import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.LocationListener;
import com.google.android.gms.location.LocationRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.places.Place;
import com.google.android.gms.location.places.Places;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.CircleOptions;
import com.google.android.gms.maps.model.LatLng;
import com.google.android.gms.maps.model.LatLngBounds;
import com.google.android.gms.maps.model.MarkerOptions;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.GeoLocatedBeaconScanner;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.HashSet;
import java.util.Set;

import javax.inject.Inject;

import io.realm.Realm;
import io.realm.RealmResults;


public class GeoMapFragment extends SupportMapFragment {

    private static RoboLogger LOG = new RoboLogger(GeoMapFragment.class);

    private Handler currentLocationZoomHandler = new Handler();

    protected GoogleApiClient googleApiClient;

    protected GoogleMap googleMap;

    protected Set<Place> currentGeoFencePlaces = new HashSet<>();

    @Inject
    protected BeaconDao beaconDao;

    private Realm realm;

    public GeoMapFragment() {
        RBApplication.getInstance().getGraph().inject(this);

        setupMapView();
    }

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);

        realm = Realm.getDefaultInstance();

        if (googleApiClient == null) {
            connectToGoogleAPIClient();
        }
    }

    @Override
    public void onResume() {
        super.onResume();

        if (googleApiClient != null && googleApiClient.isConnected()) {
            // If we're not actively showing geo location, let's do it
            // again now...
            zoomToAndPopulateGeoFences();
        }


        Snackbar.make(getView(), getString(R.string.scanning_for_nearby_buttons), Snackbar.LENGTH_LONG).show();
    }

    @Override
    public void onPause() {
        super.onPause();

        if (null != googleApiClient) {
            googleApiClient.disconnect();
        }

        if (null != realm) {
            realm.close();
        }

        currentLocationZoomHandler.removeCallbacks(zoomAndTrackCurrentLocationRunnable);
    }

    private void connectToGoogleAPIClient() {
        googleApiClient = new GoogleApiClient.Builder(getActivity())
                .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                    @Override
                    public void onConnected(@Nullable Bundle bundle) {
                        LOG.d("GoogleClient connection successful.");

                        zoomToAndPopulateGeoFences();
                    }

                    @Override
                    public void onConnectionSuspended(int i) {
                        // The connection to Google Play services was lost for some reason. We call connect() to
                        // attempt to re-establish the connection.
                        LOG.d("GoogleClient connection suspended");
                        googleApiClient.connect();
                    }
                })
                .addOnConnectionFailedListener(connectionResult -> LOG.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.getErrorCode()))
                .addApi(LocationServices.API)
                .addApi(Places.GEO_DATA_API)
                .addApi(Places.PLACE_DETECTION_API)
                .build();
        googleApiClient.connect();
    }

    // Register for changes to what beacons have been 'geo located' with a placeId.
    private void zoomToAndPopulateGeoFences() {

        LOG.d("Updating map with current geoFences ...");

        // First consider all geoLocated beacons ...
        RealmResults<EddystoneBeacon> geoLocatedBeacons = beaconDao.getGeoLocatedBeacons(realm);
        Set<String> placeIdSet = new HashSet<>();
        for (EddystoneBeacon geoLocatedBeacon : geoLocatedBeacons) {
            placeIdSet.add(geoLocatedBeacon.getPlaceId());
        }
        if (!placeIdSet.isEmpty() && placeIdSet.size() > 1) {
            Places.GeoDataApi.getPlaceById(googleApiClient, placeIdSet.toArray(new String[]{})).setResultCallback(places -> {

                // First we create a large region containing all geobeacon locations ...
                LatLngBounds.Builder boundsBuilder = new LatLngBounds.Builder();

                LOG.d("Building bounds for all geo-located beacons ...");
                // we now have meta-data associated with these places...
                for (Place place : places) {
                    LOG.d("Including place '" + place + "'.");
                    currentGeoFencePlaces.add(place);
                    boundsBuilder.include(place.getLatLng());

                    googleMap.addCircle(new CircleOptions()
                        .center(place.getLatLng())
                        .radius(GeoLocatedBeaconScanner.GEO_FENCE_RADIUS_METERS)
                        .strokeWidth(2)
                        .strokeColor(getContext().getColor(R.color.red))
                        .fillColor(getContext().getColor(R.color.light_blue_70))
                        .clickable(false));
                }
                LatLngBounds bounds = boundsBuilder.build();

                // First we zoom down map to include all our geo beacons
                googleMap.animateCamera(CameraUpdateFactory.newLatLngBounds(bounds, 100));

                currentLocationZoomHandler.postDelayed(zoomAndTrackCurrentLocationRunnable, 5000);
            });
        } else {
            zoomToAndTrackCurrentLocation();
        }
    }

    private Runnable zoomAndTrackCurrentLocationRunnable = new Runnable() {
        @Override
        public void run() {
            // Now we zoom in to current location ...
            GeoMapFragment.this.zoomToAndTrackCurrentLocation();
        }
    };

    // It is assumed this fragment will not be resumed
    // unless this permission has already been obtained
    // from user.
    @SuppressWarnings("MissingPermission")
    private void setupMapView() {

        // wait for map to become ready ...
        getMapAsync(googleMap -> {
            this.googleMap = googleMap;

            googleMap.setMyLocationEnabled(true);
            googleMap.getUiSettings().setMyLocationButtonEnabled(true);
            googleMap.getUiSettings().setScrollGesturesEnabled(true);
        });
    }

    // It is assumed this fragment will not be resumed
    // unless this permission has already been obtained
    // from user.
    @SuppressWarnings("MissingPermission")
    protected void zoomToAndTrackCurrentLocation() {

        Location lastKnownLocation = LocationServices.FusedLocationApi.getLastLocation(googleApiClient);
        LOG.d("First using last known location: " + lastKnownLocation);
        updateCurrentLocationOnMap(lastKnownLocation);

        LocationServices.FusedLocationApi.requestLocationUpdates(googleApiClient, renderLocationRequest(), new LocationListener() {
            @Override
            public void onLocationChanged(Location location) {
                LOG.d("Building bounds for all geo-located beacons ...");
                updateCurrentLocationOnMap(location);
            }
        });
        LOG.d("Registered for location updates.");
    }

    @SuppressWarnings("MissingPermission")
    private void updateCurrentLocationOnMap(Location location) {

        LOG.d("Location update received.");
        LatLng currentLatLng = new LatLng(location.getLatitude(), location.getLongitude());

        googleMap.animateCamera(CameraUpdateFactory.newLatLngZoom(currentLatLng, 15.0f));
        googleMap.addMarker(new MarkerOptions().position(currentLatLng));

        // Set the map type back to normal.
        googleMap.setMapType(GoogleMap.MAP_TYPE_NORMAL);
    }

    private LocationRequest renderLocationRequest() {
        LocationRequest locationRequest = new LocationRequest();
        locationRequest.setInterval(10000);
        locationRequest.setFastestInterval(5000);
        locationRequest.setPriority(LocationRequest.PRIORITY_HIGH_ACCURACY);

        return locationRequest;
    }
}
