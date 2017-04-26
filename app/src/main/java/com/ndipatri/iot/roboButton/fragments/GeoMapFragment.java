package com.ndipatri.iot.roboButton.fragments;

import android.location.Location;
import android.os.Bundle;
import android.util.Log;

import com.android.annotations.Nullable;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.places.Places;
import com.google.android.gms.maps.CameraUpdateFactory;
import com.google.android.gms.maps.GoogleMap;
import com.google.android.gms.maps.SupportMapFragment;
import com.google.android.gms.maps.model.LatLng;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import static com.google.android.gms.location.LocationServices.FusedLocationApi;


public class GeoMapFragment extends SupportMapFragment {

    private static RoboLogger LOG = new RoboLogger(GeoMapFragment.class);

    protected GoogleApiClient googleApiClient;

    protected GoogleMap googleMap;

    public GeoMapFragment() {
        RBApplication.getInstance().getGraph().inject(this);
    }

    @Override
    public void onResume() {
        super.onResume();

        initialize();
    }

    protected void initialize() {

        if (null != googleApiClient) {
            // idempotent
            setupMap();
        }

        LOG.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(getActivity())
                .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                    @Override
                    public void onConnected(@Nullable Bundle bundle) {
                        LOG.d("GoogleClient connection successful.");

                        setupMap();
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

        if (!googleApiClient.isConnected()) {
            if (!googleApiClient.isConnecting()) {
                googleApiClient.connect();
            }
        }
    }

    // It is assumed this fragment will not be resumed
    // unless this permission has already been obtained
    // from user.
    @SuppressWarnings("MissingPermission")
    private void setupMap() {

        // wait for map to become ready ...
        getMapAsync(googleMap -> {
            this.googleMap = googleMap;

            googleMap.setMyLocationEnabled(true);
            googleMap.getUiSettings().setMyLocationButtonEnabled(true);
        });
    }

    @SuppressWarnings("MissingPermission")
    private void getDeviceLocation() {
        Location lastLocation = FusedLocationApi.getLastLocation(googleApiClient);

        /**
        // Set the map's camera position to the current location of the device.
        if (mCameraPosition != null) {
            mMap.moveCamera(CameraUpdateFactory.newCameraPosition(mCameraPosition));
        } else if (mLastKnownLocation != null) {
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(
                    new LatLng(mLastKnownLocation.getLatitude(),
                            mLastKnownLocation.getLongitude()), DEFAULT_ZOOM));
        } else {
            Log.d(TAG, "Current location is null. Using defaults.");
            mMap.moveCamera(CameraUpdateFactory.newLatLngZoom(mDefaultLocation, DEFAULT_ZOOM));
            mMap.getUiSettings().setMyLocationButtonEnabled(false);
        }
         **/
    }

}
