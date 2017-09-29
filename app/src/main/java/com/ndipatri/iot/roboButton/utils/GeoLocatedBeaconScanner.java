package com.ndipatri.iot.roboButton.utils;

import android.Manifest;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.support.annotation.Nullable;
import android.support.v4.app.ActivityCompat;
import android.widget.Toast;

import com.cantrowitz.rxbroadcast.RxBroadcast;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.location.Geofence;
import com.google.android.gms.location.GeofencingEvent;
import com.google.android.gms.location.GeofencingRequest;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.places.Place;
import com.google.android.gms.location.places.PlaceFilter;
import com.google.android.gms.location.places.PlaceLikelihood;
import com.google.android.gms.location.places.Places;
import com.ndipatri.iot.roboButton.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import io.reactivex.Observable;
import io.reactivex.disposables.Disposable;
import io.reactivex.subjects.PublishSubject;
import io.reactivex.subjects.Subject;
import io.realm.Realm;
import io.realm.RealmResults;

import static com.google.android.gms.location.Geofence.GEOFENCE_TRANSITION_DWELL;
import static com.google.android.gms.location.Geofence.GEOFENCE_TRANSITION_ENTER;
import static com.google.android.gms.location.Geofence.GEOFENCE_TRANSITION_EXIT;
import static com.google.android.gms.location.Geofence.NEVER_EXPIRE;
import static com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_DWELL;
import static com.google.android.gms.location.GeofencingRequest.INITIAL_TRIGGER_ENTER;

public class GeoLocatedBeaconScanner {

    public static final String GEOFENCE_UPDATE_INTENT_ACTION = "com.ndipatri.iot.roboButton.intent.action.GEOFENCE_UPDATE";

    public static final int GEO_FENCE_RADIUS_METERS = 300;

    // NJD TODO - should be made longer once testing is complete
    public static final int GEO_FENCE_LOITERING_DELAY_MILLIS = 30000;

    private static RoboLogger LOG = new RoboLogger(GeoLocatedBeaconScanner.class);

    protected GoogleApiClient googleApiClient;

    protected PendingIntent geoFencePendingIntent;

    Disposable locationUpdateDisposable;

    private final Subject<Boolean> geoLocationSubject = PublishSubject.create();

    protected Context context;

    protected BeaconDao beaconDao;

    private Realm realm;

    private RealmResults<EddystoneBeacon> geoLocatedBeacons;

    // All placeIds that are associated with our beacons.
    private Set<String> relevantPlaceIds = new HashSet<>();

    private boolean nearBeacon = false;

    public GeoLocatedBeaconScanner(Context context, BeaconDao beaconDao) {
        this.context = context;
        this.beaconDao = beaconDao;

        realm = Realm.getDefaultInstance();

        createLocationServicesAPIConnection();
    }

    public void reconnect() {
        if (null != googleApiClient) {
            LOG.d("Reconnecting to GoogleAPI client...");
            googleApiClient.disconnect();
            googleApiClient.connect();
        }
    }

    public Observable<Boolean> getGeoLocationEvents() {
        return geoLocationSubject

                // only emit if change from previous value
                .distinctUntilChanged();
    }

    // Register for changes to what beacons have been 'geo located' with a placeId.
    private RealmResults<EddystoneBeacon> registerForGeoLocatedBeacons() {

        RealmResults<EddystoneBeacon> geoLocatedBeacons = beaconDao.getGeoLocatedBeacons(realm);
        geoLocatedBeacons.addChangeListener(updatedGeoLocatedBeacons -> {
            processNewGeoLocatedBeaconUpdate(updatedGeoLocatedBeacons);
        });

        processNewGeoLocatedBeaconUpdate(geoLocatedBeacons);

        return geoLocatedBeacons;
    }

    private void processNewGeoLocatedBeaconUpdate(RealmResults<EddystoneBeacon> geoLocatedBeacons) {
        LOG.d("GeoLocatedBeacons list updated...(" + geoLocatedBeacons + ").");

        Set<String> newPlaceIdSet = new HashSet<>();
        for (EddystoneBeacon geoLocatedBeacon : geoLocatedBeacons) {
            newPlaceIdSet.add(geoLocatedBeacon.getPlaceId());
        }

        updateGeoFences(newPlaceIdSet);
    }

    private Disposable registerForLocationUpdateBroadcast() {

        IntentFilter filter = new IntentFilter();
        filter.addAction(GEOFENCE_UPDATE_INTENT_ACTION);

        return RxBroadcast.fromBroadcast(context, filter).subscribe(intent -> {

            GeofencingEvent geofencingEvent = GeofencingEvent.fromIntent(intent);
            LOG.d("LocationUpdate received: '" + geofencingEvent.toString() + "'.");
            /**
            Toast.makeText(context,
                           "LocationUpdate Received: " + geofencingEvent.toString(),
                           Toast.LENGTH_LONG).show();
             **/

            if (geofencingEvent.hasError()) {
                LOG.e("Error receiving location update: '" + geofencingEvent.getErrorCode());
                return;
            }

            checkForProximityToFence();
        });
    }

    public void checkForProximityToFence() {

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            LOG.d("The GeoLocation feature will not work as we've not received proper user permission.");

            return;
        }

        if (null != geoLocatedBeacons && !geoLocatedBeacons.isEmpty()) {
            List<String> placeIds = new ArrayList<>();
            for (EddystoneBeacon geoLocatedBeacon : geoLocatedBeacons) {
                placeIds.add(geoLocatedBeacon.getPlaceId());
            }

            LOG.d("Requesting proximity to PlaceIds: " + placeIds);
            Places.PlaceDetectionApi
                    .getCurrentPlace(googleApiClient,
                            new PlaceFilter(false, placeIds)).setResultCallback(placeLikelihoods -> {

                LOG.d("Calculating likelihood of nearby beacon...(likelihoods=" + placeLikelihoods + ").");

                // if only one returned likelihood, we can assume it's nearby
                boolean currentNearBeacon = placeLikelihoods.getCount() == 1;

                if (!currentNearBeacon) {
                    // instead we need to compare the values...

                    for (PlaceLikelihood likelihood : placeLikelihoods) {
                        // if it's remotely close, we'll take it.
                        LOG.d("Current Likelihood PlaceId: '" + likelihood.getPlace().getId() + "' (" + likelihood.getLikelihood() + ").");

                        if (likelihood.getLikelihood() > 0.0f) {
                            currentNearBeacon = true;
                            break;
                        }
                    }
                }
                this.nearBeacon = currentNearBeacon;

                LOG.d("Beacon probably " + (nearBeacon ? "is" : "is not") + " nearby.");

                geoLocationSubject.onNext(nearBeacon);
            });
        }
    }

    protected void createLocationServicesAPIConnection() {

        LOG.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(context)
                .addConnectionCallbacks(new GoogleApiClient.ConnectionCallbacks() {
                    @Override
                    public void onConnected(@Nullable Bundle bundle) {
                        LOG.d("GoogleClient connection successful.");

                        geoLocatedBeacons = registerForGeoLocatedBeacons();
                        locationUpdateDisposable = registerForLocationUpdateBroadcast();
                        checkForProximityToFence();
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

    protected void updateGeoFences(Set<String> newPlaceIdSet) {

        LOG.d("Current fence status: '" + nearBeacon + "'.");

        if (!googleApiClient.isConnected()) {
            LOG.d("Ignoring fence update as we're not yet connection to GoogleClient.");
            return;
        }

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            LOG.d("Ignoring fence update as we've not yet received user permissions.");
            return;
        }

        if (!relevantPlaceIds.equals(newPlaceIdSet)) {

            LOG.d("Fence source data has changed.  Update geoFences ...");
            this.relevantPlaceIds = newPlaceIdSet;

            if (!newPlaceIdSet.isEmpty()) {
                Places.GeoDataApi.getPlaceById(googleApiClient, newPlaceIdSet.toArray(new String[]{})).setResultCallback(places -> {

                    // we now have meta-data associated with these places...
                    List<Geofence> geoFenceList = new ArrayList<>();
                    for (Place place : places) {
                        LOG.d("GeoFence: " + place.getName() + ".");
                        geoFenceList.add(renderGeoFence(place));
                    }

                    // free up memory
                    places.release();

                    GeofencingRequest geoFencingRequest = generateGeoFencingRequest(geoFenceList);

                    LocationServices.GeofencingApi
                            .removeGeofences(googleApiClient,
                                    getGeofencePendingIntent());

                    LocationServices.GeofencingApi
                            .addGeofences(googleApiClient,
                                    geoFencingRequest,
                                    getGeofencePendingIntent()
                            ).setResultCallback(status -> LOG.d("Geofence registration result: " + status));
                });
            } else {
                LocationServices.GeofencingApi
                        .removeGeofences(googleApiClient,
                                getGeofencePendingIntent());
            }
        } else {
            LOG.d("Fence source data has not changed.  Ignoring.");
        }
    }

    private GeofencingRequest generateGeoFencingRequest(List<Geofence> geoFenceList) {
        GeofencingRequest.Builder builder = new GeofencingRequest.Builder();
        builder.setInitialTrigger(INITIAL_TRIGGER_DWELL|INITIAL_TRIGGER_ENTER);
        builder.addGeofences(geoFenceList);

        return builder.build();
    }

    protected Geofence renderGeoFence(Place place) {

        return new Geofence.Builder()
                .setRequestId(place.getId())

                .setCircularRegion(
                        place.getLatLng().latitude,
                        place.getLatLng().longitude,
                        GEO_FENCE_RADIUS_METERS
                )
                .setExpirationDuration(NEVER_EXPIRE)
                // this has impact on battery i believe

                .setTransitionTypes(GEOFENCE_TRANSITION_ENTER | GEOFENCE_TRANSITION_EXIT | GEOFENCE_TRANSITION_DWELL)
                .setLoiteringDelay(GEO_FENCE_LOITERING_DELAY_MILLIS)
                .build();
    }

    private PendingIntent getGeofencePendingIntent() {
        // Reuse the PendingIntent if we already have it.
        if (geoFencePendingIntent != null) {
            return geoFencePendingIntent;
        }

        Intent geoFenceIntent = new Intent(GEOFENCE_UPDATE_INTENT_ACTION);
        geoFencePendingIntent = PendingIntent.getBroadcast(context, 0, geoFenceIntent, PendingIntent.FLAG_CANCEL_CURRENT);

        return geoFencePendingIntent;
    }
}
