package com.ndipatri.iot.roboButton.utils;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.pm.PackageManager;
import android.location.Location;
import android.os.Bundle;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.support.v4.app.ActivityCompat;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.LocationServices;
import com.ndipatri.iot.roboButton.RBApplication;

/**
 * This services ensures we are always scanning for beacons, even if the application is in the
 * background.  This service can be started again and again to change the mode of beacon scanning
 * between foreground and background.
 */
public class LocationHelper {

    private static RoboLogger Log = new RoboLogger(LocationHelper.class);

    protected BusProvider bus;

    protected LocationListener locationListener;

    /**
     * Provides the entry point to Google Play services.
     */
    protected GoogleApiClient googleApiClient;

    public LocationHelper(BusProvider bus) {
        this.bus = bus;
    }

    public void getLocation(LocationListener locationListener) {
        this.locationListener = locationListener;
        createLocationAPIConnection();

        // NJD TODO - kill connection after location is reported!!!
    }

    private interface LocationListener {
        void provideLocation(Location location);

        void permissionFailed(); // indicates proper ACCESS_COARSE_LOCATION
        // permission was not granted by user.
    }

    private void destroyLocationAPIConnection() {
        googleApiClient.disconnect();
    }

    protected void createLocationAPIConnection() {

        Log.d("Starting Google API client...");
        googleApiClient =
                new GoogleApiClient.Builder(RBApplication.getInstance().getApplicationContext())
                        .addConnectionCallbacks(
                                new GoogleApiClient.ConnectionCallbacks() {

                                    @Override
                                    public void onConnected(@Nullable Bundle bundle) {
                                        Log.d("GoogleClient connection successful.");

                                        if (ActivityCompat.checkSelfPermission(
                                                RBApplication.getInstance().getApplicationContext(),
                                                Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED && ActivityCompat.checkSelfPermission(RBApplication.getInstance().getApplicationContext(), Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                                            locationListener.permissionFailed();
                                            return;
                                        }

                                        Location lastKnownLocation = LocationServices.FusedLocationApi.getLastLocation(googleApiClient);
                                    }

                                    @Override
                                    public void onConnectionSuspended(int i) {
                                        // The connection to Google Play services was lost for some reason. We call connect() to
                                        // attempt to re-establish the connection.
                                        Log.d("GoogleClient connection suspended");
                                        googleApiClient.connect();
                                    }
                                })
                        .addOnConnectionFailedListener(
                                new GoogleApiClient.OnConnectionFailedListener() {
                                    @Override
                                    public void onConnectionFailed(@NonNull ConnectionResult connectionResult) {
                                        Log.d("GoogleClient connection failed: ConnectionResult.getErrorCode() = " + connectionResult.getErrorCode());
                                    }
                                })
                        .addApi(LocationServices.API)
                        .build();

        if (!googleApiClient.isConnected())

        {
            if (!googleApiClient.isConnecting()) {
                googleApiClient.connect();
            }
        }
    }
}
