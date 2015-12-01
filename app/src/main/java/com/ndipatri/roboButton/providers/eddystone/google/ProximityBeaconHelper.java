package com.ndipatri.roboButton.providers.eddystone.google;

import android.support.annotation.Nullable;
import android.util.Log;

import com.google.android.apps.common.testing.deps.guava.io.BaseEncoding;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.roboButton.utils.BusProvider;
import com.squareup.okhttp.Callback;
import com.squareup.okhttp.Request;
import com.squareup.okhttp.Response;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class ProximityBeaconHelper {

    private static final String TAG = ProximityBeaconHelper.class.getCanonicalName();

    public interface ProximityBeaconCallback {
        void onFailure();
        void onSuccess(@Nullable String responseValue);
    }

    protected final ProximityBeaconProvider proximityBeaconProvider;


    public ProximityBeaconHelper(final ProximityBeaconProvider proximityBeaconProvider) {
        this.proximityBeaconProvider = proximityBeaconProvider;
    }

    /**
     * This retrieves this beacon's description from the Google Cloud (using Proximity API).
     *
     * The callback's onSuccess() method is only called if a non-empty description is actually retrieved.
     *
     * @param eddystoneBeacon
     * @param callback
     */
    public void retrieveBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                          final ProximityBeaconCallback callback) {

        // NJD TODO - retrieve attachment...
    }

    /**
     * This updates this beacon's description in the Google Cloud (using Proximity API)
     *
     * @param eddystoneBeacon
     * @param description
     * @param callback
     */
    public void updateBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                        final String description,
                                        final ProximityBeaconCallback callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        registerBeacon(apiBeacon, new ProximityBeaconCallback() {
            @Override
            public void onFailure() {
                Log.d(TAG, "ProximityAPI: Failed to register.");
                callback.onFailure();
            }

            @Override
            public void onSuccess(@Nullable String responseValue) {
                Log.d(TAG, "ProximityAPI: Activating beacon...");
                activateBeacon(apiBeacon, new ProximityBeaconCallback() {
                    @Override
                    public void onFailure() {
                        callback.onFailure();
                    }

                    @Override
                    public void onSuccess(String responseValue) {

                        Log.d(TAG, "ProximityAPI: Attaching Description to Beacon...");
                        createAttachment(apiBeacon,
                                "beaconDescription",
                                "string",
                                description,
                                callback);
                    }
                });
            }
        });
    }

    protected void createAttachment(final Beacon apiBeacon, final String namespace, final String type, final String value, final ProximityBeaconCallback callback) {

        final JSONObject attachmentJSONObject;
        try {
            attachmentJSONObject = new JSONObject().put("namespacedType", namespace + "/" + type)
                    .put("data", BaseEncoding.base64().encode(value.getBytes()));
        } catch (JSONException e) {
            Log.e(TAG, "Invalid attachment data.", e);
            callback.onFailure();
            return;
        }

        proximityBeaconProvider.createAttachment(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to attach.", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(Response response) throws IOException {
                        if (response.isSuccessful()) {
                            Log.d(TAG, "ProximityAPI: Assigned attachment with value length '" + value.getBytes().length + "'.");
                            callback.onSuccess(Integer.toString(value.getBytes().length));

                        } else {
                            Log.e(TAG, "ProximityAPI: Failed to attach description.");
                            callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName(), attachmentJSONObject);
    }

    protected void activateBeacon(final Beacon apiBeacon, final ProximityBeaconCallback callback) {
        proximityBeaconProvider.activateBeacon(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to activate.", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(Response response) throws IOException {
                        if (response.isSuccessful()) {
                            Log.d(TAG, "ProximityAPI: Activation successful.");

                            callback.onSuccess(null);

                        } else {
                            Log.d(TAG, "ProximityAPI: Failed to activate.");
                            callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName());
    }

    protected void registerBeacon(final Beacon apiBeacon, final ProximityBeaconCallback callback) {

        final JSONObject apiBeaconJson;
        try {
            apiBeaconJson = apiBeacon.toJson();
        } catch (Exception ex) {
            Log.e(TAG, "Failed to Register beacon.", ex);
            callback.onFailure();
            return;
        }

        proximityBeaconProvider.registerBeacon(

                new Callback() {

                    public void onFailure(Request request, IOException e) {
                        Log.d(TAG, "ProximityAPI: Failed to register.");
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(final Response response) throws IOException {
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: Register Response body (" + body + ").");
                        if (response.isSuccessful()) {
                            try {
                                JSONObject json = new JSONObject(body);
                                if (json.length() > 0) {

                                    // Activate, deactivate and decommission return empty
                                    // responses. Register returns a beacon object.
                                    Beacon responseBeacon = new Beacon(json);

                                    if (apiBeacon.getBeaconName().equals(responseBeacon.getBeaconName())) {

                                        Log.d(TAG, "ProximityAPI: Registration successful.");
                                        callback.onSuccess(null);
                                    } else {
                                        Log.e(TAG, "Could not render returned beacon during registartion.");
                                        callback.onFailure();
                                    }
                                } else {
                                    Log.e(TAG, "Received empty response from beacon registration attempt.");
                                    callback.onFailure();
                                }
                            } catch (JSONException e) {
                                Log.e(TAG, "Failed to render Beacon from JSON response.", e);
                            }
                        } else {
                            Log.e(TAG, "Failed to Register beacon.");
                            callback.onFailure();
                        }
                    }
                }, apiBeaconJson);

    }
}
