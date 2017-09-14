package com.ndipatri.iot.roboButton.services;

import android.Manifest;
import android.app.IntentService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.support.v4.app.ActivityCompat;
import android.widget.Toast;

import com.android.annotations.Nullable;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.GeofencingEvent;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.places.PlaceFilter;
import com.google.android.gms.location.places.PlaceLikelihood;
import com.google.android.gms.location.places.Places;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import java.util.ArrayList;
import java.util.List;

import javax.inject.Inject;

import io.realm.Realm;
import io.realm.RealmResults;

/**
 * Uses Places API to determine if we are currently within a Beacon geo-fence.  If so
 * start beacon scanning...???
 */

public class LocationUpdateReceiver extends BroadcastReceiver {

    private static RoboLogger LOG = new RoboLogger(LocationUpdateReceiver.class);

    public static final String ACTION_LOCATION_UPDATE = "com.ndipatri.iot.roboButton.services.action.LOCATION_UPDATE";

    private GoogleApiClient googleApiClient;

    @Inject
    protected BeaconDao beaconDao;

    public LocationUpdateReceiver() {
        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent != null) {

            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                LOG.d("The GeoLocation feature will not work as we've not received proper user permission.");

                return;
            }

            GeofencingEvent geofencingEvent = GeofencingEvent.fromIntent(intent);
            LOG.d("LocationUpdate received: '" + geofencingEvent.toString() + "'.");
            Toast.makeText(this,
                    "LocationUpdate Received: " + geofencingEvent.toString(),
                    Toast.LENGTH_LONG).show();

            if (geofencingEvent.hasError()) {
                LOG.e("Error receiving location update: '" + geofencingEvent.getErrorCode());
                return;
            }

            createLocationServicesAPIConnection();
        }
    }

    private void createLocationServicesAPIConnection() {

        LOG.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(this)
                .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                    @Override
                    public void onConnected(@Nullable Bundle bundle) {
                        LOG.d("GoogleClient connection successful.");

                        checkForNearbyBeacons();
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

    private void checkForNearbyBeacons() {

        Realm realm = Realm.getDefaultInstance();

        RealmResults<EddystoneBeacon> geoLocatedBeacons = beaconDao.getGeoLocatedBeacons(realm);
        List<String> placeIds = new ArrayList<>();
        for (EddystoneBeacon geoLocatedBeacon : geoLocatedBeacons) {
            placeIds.add(geoLocatedBeacon.getPlaceId());
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            LOG.d("Ignoring fence update as we've not yet received user permissions.");
            return;
        }

        Places.PlaceDetectionApi
                .getCurrentPlace(googleApiClient,
                        new PlaceFilter(false, placeIds)).setResultCallback(placeLikelihoods -> {

            LOG.d("Calculating likelihood of nearby beacon...(likelihoods=" + placeLikelihoods + ").");
            boolean nearBeacon = false;
            for (PlaceLikelihood likelihood : placeLikelihoods) {
                // if it's remotely close, we'll take it.
                nearBeacon = true;
                break;
            }

            LOG.d("Beacon probably " + (nearBeacon ? "is" : "is not") + " nearby.");

            geoLocationSubject.onNext(nearBeacon);

            googleApiClient.disconnect(); ???
        });
    }
}
