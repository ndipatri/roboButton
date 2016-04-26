package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.api.GoogleApiClient;
import com.google.android.gms.common.api.ResultCallback;
import com.google.android.gms.common.api.Status;
import com.google.android.gms.location.ActivityRecognition;
import com.google.android.gms.location.DetectedActivity;
import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.services.DetectedUserActivitiesIntentService;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.UserActivityConstants;

import java.util.ArrayList;

/**
 * Implementations of this class are responsible for beacon scanning.
 * <p>
 * Scanning can be 're-started' in either background or foreground mode.
 * <p>
 * As beacons are found and lost, their state are maintained by this class using the 'beaconDao'.
 * <p>
 * This class also emits the 'BeaconLost' and 'BeaconFound' events on the Otto bus.
 */
public abstract class BeaconDiscoveryProvider implements GoogleApiClient.ConnectionCallbacks,
                                                         GoogleApiClient.OnConnectionFailedListener,
                                                         ResultCallback<Status> {

    private static RoboLogger Log = new RoboLogger(BeaconDiscoveryProvider.class);

    protected boolean scanning = false;
    protected boolean inBackground;

    protected final Context context;
    protected final BusProvider bus;
    protected final BeaconDao beaconDao;
    protected final ProximityBeaconHelper proximityBeaconHelper;

    /**
     * Provides the entry point to Google Play services.
     */
    protected GoogleApiClient googleApiClient;

    /**
     * A receiver for DetectedActivity objects broadcast by the
     * {@code ActivityDetectionIntentService}.
     */
    protected ActivityDetectionBroadcastReceiver activityDetectionBroadcastReceiver;

    protected abstract void onStartBeaconDiscovery();
    protected abstract void onStopBeaconDiscovery();

    public BeaconDiscoveryProvider(final Context context, final BusProvider bus, final BeaconDao beaconDao, final ProximityBeaconHelper proximityBeaconHelper) {
        this.context = context;
        this.bus = bus;
        this.beaconDao = beaconDao;
        this.proximityBeaconHelper = proximityBeaconHelper;
        this.activityDetectionBroadcastReceiver = new ActivityDetectionBroadcastReceiver();
        beaconDao.declareAllLost();
    }

    public void startBeaconDiscovery(final boolean inBackground) {
        this.inBackground = inBackground;

        if (scanning) {
            // make this request idempotent
            return;
        }
        scanning = true;

        buildGoogleApiClient();

        googleApiClient.connect();

        onStartBeaconDiscovery();
    }

    public void stopBeaconDiscovery() {
        scanning = false;

        googleApiClient.disconnect();
        onStopBeaconDiscovery();
    }

    /**
     * Builds a GoogleApiClient. Uses the {@code #addApi} method to request the
     * ActivityRecognition API.
     */
    protected synchronized void buildGoogleApiClient() {
        Log.d("Starting Google API client...");
        googleApiClient = new GoogleApiClient.Builder(context)
                .addConnectionCallbacks(this)
                .addOnConnectionFailedListener(this)
                .addApi(ActivityRecognition.API)
                .build();
    }

    protected void processBeaconFound(final EddystoneBeacon beacon) {
        Log.d("Found beacon! (" + beacon + "')");

        // Some beacon information is stored in the Google Cloud so it's available to
        // all consumers of these beacons and is mutable.
        //
        // We could use Google's NearbyAPI, but it has requirements on the foregrounded-ness of
        // our app, so we use the ProximityAPI, particularly since we're already using it...
        //
        retrieveBeaconInfoFromCloud(beacon);

        beaconDao.putNearbyBeacon(beacon);

        // Since we've found a beacon, we immediately emit event.  If the above 'information' retrieval succeeds,
        // it will emit another.
        bus.post(new BeaconFoundEvent(beacon));
    }

    protected void processBeaconLost(EddystoneBeacon beacon) {
        Log.d("Lost beacon! (" + beacon + "')");
        beaconDao.declareLost(beacon);
        bus.post(new BeaconLostEvent(beacon));
    }

    protected void retrieveBeaconInfoFromCloud(final EddystoneBeacon beacon) {

        // We use the unauthorized version so the user isn't challenged in any way: the user's google account
        // doesn't have to be declared.
        proximityBeaconHelper.retrieveAttachment(beacon, new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {
            @Override
            public void onFailure() {
                Log.d("Exception while retrieving information for found beacon.");
            }

            @Override
            public void onSuccess(Optional<BeaconAttachment> beaconAttachment) {

                if (beaconAttachment.isPresent()) {
                    Log.d("Information retrieved for found beacon: '" + beaconAttachment.get() + "'.");

                    beacon.setDescription(beaconAttachment.get().getBeaconDescription());
                    beacon.setDistanceThreshold(beaconAttachment.get().getBeaconRange());
                    beaconDao.putNearbyBeacon(beacon);

                    bus.post(new BeaconFoundEvent(beacon));
                } else {
                    Log.d("No information exists for found beacon!");
                }
            }
        });
    }

    protected Optional<EddystoneBeacon> getExistingBeacon(String hardwareAddress) {
        return beaconDao.getBeacon(hardwareAddress);
    }

    /**
     * Receiver for intents sent by DetectedActivitiesIntentService via a sendBroadcast().
     * Receives a list of one or more DetectedActivity objects associated with the current state of
     * the device.
     */
    public class ActivityDetectionBroadcastReceiver extends BroadcastReceiver {
        protected static final String TAG = "activity-detection-response-receiver";

        @Override
        public void onReceive(Context context, Intent intent) {
            ArrayList<DetectedActivity> updatedActivities =
                    intent.getParcelableArrayListExtra(UserActivityConstants.ACTIVITY_EXTRA);

            Toast.makeText(context, "User Detected Activities: " + updatedActivities, Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Runs when a GoogleApiClient object successfully connects.
     */
    @Override
    public void onConnected(Bundle connectionHint) {
        Log.d("Connected to GoogleApiClient");
        requestActivityUpdates();
    }

    @Override
    public void onConnectionFailed(ConnectionResult result) {
        // Refer to the javadoc for ConnectionResult to see what error codes might be returned in
        // onConnectionFailed.
        Log.d("Connection failed: ConnectionResult.getErrorCode() = " + result.getErrorCode());
    }

    @Override
    public void onConnectionSuspended(int cause) {
        // The connection to Google Play services was lost for some reason. We call connect() to
        // attempt to re-establish the connection.
        Log.d("Connection suspended");
        googleApiClient.connect();
    }

    /**
     * Registers for activity recognition updates using
     * {@link com.google.android.gms.location.ActivityRecognitionApi#requestActivityUpdates} which
     * returns a {@link com.google.android.gms.common.api.PendingResult}. Since this activity
     * implements the PendingResult interface, the activity itself receives the callback, and the
     * code within {@code onResult} executes. Note: once {@code requestActivityUpdates()} completes
     * successfully, the {@code DetectedActivitiesIntentService} starts receiving callbacks when
     * activities are detected.
     */
    public void requestActivityUpdates() {
        ActivityRecognition.ActivityRecognitionApi.requestActivityUpdates(
                googleApiClient,
                UserActivityConstants.DETECTION_INTERVAL_IN_MILLISECONDS,
                getActivityDetectionPendingIntent()
        ).setResultCallback(this);
    }

   /*
    * Gets a PendingIntent to be sent for each activity detection.
    */
    private PendingIntent getActivityDetectionPendingIntent() {
        Intent intent = new Intent(context, DetectedUserActivitiesIntentService.class);

        // We use FLAG_UPDATE_CURRENT so that we get the same pending intent back when calling
        // requestActivityUpdates() and removeActivityUpdates().
        return PendingIntent.getService(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /**
     * Runs when the result of calling requestActivityUpdates() and removeActivityUpdates() becomes
     * available. Either method can complete successfully or with an error.
     *
     * @param status The Status returned through a PendingIntent when requestActivityUpdates()
     *               or removeActivityUpdates() are called.
     */
    public void onResult(Status status) {
        if (status.isSuccess()) {
            Log.d("Registered for user activity");
        } else {
            Log.d("Failed to register for user activity");
        }
    }
}
