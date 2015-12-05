package com.ndipatri.roboButton.providers.eddystone.google;

import android.support.annotation.Nullable;
import android.util.Log;

import com.google.android.apps.common.testing.deps.guava.base.Optional;
import com.google.android.apps.common.testing.deps.guava.io.BaseEncoding;
import com.ndipatri.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.roboButton.events.BeaconFoundEvent;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.roboButton.utils.BusProvider;
import com.squareup.okhttp.Callback;
import com.squareup.okhttp.Request;
import com.squareup.okhttp.Response;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.OptionalDataException;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class ProximityBeaconHelper {

    private static final String TAG = ProximityBeaconHelper.class.getCanonicalName();

    private static Optional<String> namespace = Optional.absent();

    public interface ProximityBeaconCallback<T> {
        void onFailure();
        void onSuccess(@Nullable T responseObject);
    }

    protected final ProximityBeaconProvider proximityBeaconProvider;


    public ProximityBeaconHelper(final ProximityBeaconProvider proximityBeaconProvider) {
        this.proximityBeaconProvider = proximityBeaconProvider;

        retrieveProjectNamespace(new ProximityBeaconCallback<String>() {
            @Override
            public void onFailure() {
                Log.d(TAG, "Since we couldn't retrieve project namespace, we cannot support attachments.");
            }

            @Override
            public void onSuccess(String namespace) {
                ProximityBeaconHelper.namespace = Optional.of(namespace);
            }
        });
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
                                        final ProximityBeaconCallback<String> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        if (!namespace.isPresent()) {
            Log.d(TAG, "Project namespace has not be retrieved, cannot update beacon description.");
            callback.onFailure();
        }

        registerAndActivateIfNecessary(apiBeacon, new ProximityBeaconCallback<Void>() {
            @Override
            public void onFailure() {
                callback.onFailure();
            }

            @Override
            public void onSuccess(@Nullable Void responseObject) {
                Log.d(TAG, "ProximityAPI: Attaching Description to Beacon...");
                createAttachment(apiBeacon,
                        "string",
                        description,
                        callback);
            }
        });
    }

    protected void registerAndActivateIfNecessary(final Beacon apiBeacon,
                                                  final ProximityBeaconCallback<Void> callback) {

        getBeacon(apiBeacon, new ProximityBeaconCallback<Beacon>() {
            @Override
            public void onFailure() {
                Log.d(TAG, "Unable to process beacon with Proximity API.");
                callback.onFailure();
            }

            @Override
            public void onSuccess(Beacon beacon) {
                Log.d(TAG, "Beacon retrieved! ('" + beacon + "')");

                if (beacon.getStatus().equals(Beacon.STATUS_NOT_FOUND) ||
                        beacon.getStatus().equals(Beacon.UNREGISTERED)) {

                    registerBeacon(apiBeacon, new ProximityBeaconCallback<String>() {
                        @Override
                        public void onFailure() {
                            Log.d(TAG, "ProximityAPI: Failed to register.");
                            callback.onFailure();
                        }

                        @Override
                        public void onSuccess(@Nullable String responseValue) {
                            Log.d(TAG, "ProximityAPI: Activating beacon...");
                            activateBeacon(apiBeacon, new ProximityBeaconCallback<String>() {
                                @Override
                                public void onFailure() {
                                    callback.onFailure();
                                }

                                @Override
                                public void onSuccess(String responseValue) {
                                    callback.onSuccess(null);
                                }
                            });
                        }
                    });
                } else if (beacon.getStatus().equals(Beacon.STATUS_INACTIVE)) {
                    activateBeacon(apiBeacon, new ProximityBeaconCallback<String>() {
                        @Override
                        public void onFailure() {
                            callback.onFailure();
                        }

                        @Override
                        public void onSuccess(String responseValue) {
                            callback.onSuccess(null);
                        }
                    });
                } else if (beacon.getStatus().equals(Beacon.STATUS_ACTIVE)) {
                    callback.onSuccess(null);
                } else {
                    callback.onFailure();
                }
            }
        });
    }

    protected void createAttachment(final Beacon apiBeacon, final String type, final String value, final ProximityBeaconCallback<String> callback) {

        if (!namespace.isPresent()) {
            callback.onFailure();
        }

        final JSONObject attachmentJSONObject;
        try {
            attachmentJSONObject = new JSONObject().put("namespacedType", String.format("%s/%s", namespace.get(), type))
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
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: Attach Response body (" + body + ").");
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

    /**
     * This retrieves this beacon's description from the Google Cloud (using Proximity API).
     *
     * The callback's onSuccess() method is only called if a non-empty description is actually retrieved.
     *
     * This method assumes the beacon is registered; if not, certainly no attachments will exist anyway.
     *
     * @param eddystoneBeacon
     * @param callback
     */
    public void retrieveBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                          final ProximityBeaconCallback<String> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Log.d(TAG, "ProximityAPI: Retrieving Description attachment for Beacon...");
        retrieveAttachment(apiBeacon,
                "string",
                callback);
    }

    protected void retrieveAttachment(final Beacon apiBeacon, final String type, final ProximityBeaconCallback<String> callback) {

        if (!namespace.isPresent()) {
            callback.onFailure();
        }

        final JSONObject attachmentRequestJSONObject;
        try {

            // build observed array
            JSONObject observation = new JSONObject();
            JSONObject advertisedId = new JSONObject()
                    .put("type", type)
                    .put("id", BaseEncoding.base64().encode(apiBeacon.getId()));
            observation.put("advertisedId", advertisedId);

            attachmentRequestJSONObject = new JSONObject().put("observations", new JSONArray().put(observation))
                                                          .put("namespacedTypes", new JSONArray().put(namespace.get() + "/" + type));

        } catch (JSONException e) {
            Log.e(TAG, "Could not render attachment request body.", e);
            callback.onFailure();
            return;
        }

        proximityBeaconProvider.getForObserved(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to retrieve attachment.", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(Response response) throws IOException {
                        if (response.isSuccessful()) {
                            try {
                                String body = response.body().string();

                                JSONObject json = new JSONObject(body);
                                if (json.length() == 0) {  // No attachment data
                                    Log.d(TAG, "No description attachment found.");
                                    callback.onFailure();
                                } else {
                                    JSONArray attachments = json.getJSONArray("attachments");
                                    for (int i = 0; i < attachments.length(); i++) {
                                        JSONObject attachment = attachments.getJSONObject(i);

                                        callback.onSuccess(attachment.getString("data"));
                                    }
                                }
                            } catch (JSONException e) {
                                Log.e(TAG, "JSONException in fetching attachments", e);
                                callback.onFailure();
                            }
                        } else {
                            Log.e(TAG, "ProximityAPI: Failed to retrieve description.");
                            callback.onFailure();
                        }
                    }
                }, attachmentRequestJSONObject);
    }

    protected void retrieveProjectNamespace(final ProximityBeaconCallback<String> callback) {
        proximityBeaconProvider.listNamespaces(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "Unable to process beacon with Proximity API.", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(final Response response) throws IOException {
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: Namespace Response body (" + body + ").");
                        if (response.isSuccessful()) {
                            try {
                                JSONObject json = new JSONObject(body);
                                JSONArray namespaces = json.getJSONArray("namespaces");
                                // At present there can be only one namespace.

                                String namespace;

                                String tmp = namespaces.getJSONObject(0).getString("namespaceName");
                                if (tmp.startsWith("namespaces/")) {
                                    namespace = tmp.substring("namespaces/".length());
                                } else {
                                    namespace = tmp;
                                }

                                callback.onSuccess(namespace);

                            } catch (JSONException e) {
                                Log.e(TAG, "Unable to process beacon with Proximity API.", e);
                                callback.onFailure();
                            }
                        } else {
                            Log.e(TAG, "Unable to process beacon with Proximity API.");
                            callback.onFailure();
                        }
                    }
                });
    }

    protected void activateBeacon(final Beacon apiBeacon, final ProximityBeaconCallback<String> callback) {
        proximityBeaconProvider.activateBeacon(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to activate with exception: ", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(final Response response) throws IOException {
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: Activate Response body (" + body + ").");
                        if (response.isSuccessful()) {
                            Log.d(TAG, "ProximityAPI: Activation successful.");

                            callback.onSuccess(null);

                        } else {
                            Log.d(TAG, "ProximityAPI: Failed to activate: '" + response + "'");
                            callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName());
    }

    protected void deactivateBeacon(final Beacon apiBeacon, final ProximityBeaconCallback<String> callback) {
        proximityBeaconProvider.deactivateBeacon(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to deactivate with exception: ", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(final Response response) throws IOException {
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: Deactivate Response body (" + body + ").");

                        if (response.isSuccessful()) {
                            Log.d(TAG, "ProximityAPI: Deactivation successful.");

                            callback.onSuccess(null);

                        } else {
                            Log.d(TAG, "ProximityAPI: Failed to deactivate: '" + response + "'");
                            callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName());
    }

    protected void registerBeacon(final Beacon apiBeacon, final ProximityBeaconCallback<String> callback) {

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
                                        Log.e(TAG, "Could not render returned beacon during registration.");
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

    protected void getBeacon(final Beacon apiBeacon, final ProximityBeaconCallback<Beacon> callback) {

        proximityBeaconProvider.getBeacon(
                new Callback() {
                    @Override
                    public void onFailure(Request request, IOException e) {
                        Log.e(TAG, "ProximityAPI: Failed to make call with exception: ", e);
                        callback.onFailure();
                    }

                    @Override
                    public void onResponse(final Response response) throws IOException {
                        String body = response.body().string();
                        Log.d(TAG, "ProximityAPI: GetBeacon Response body (" + body + ").");

                        switch (response.code()) {
                            case 200:
                                try {
                                    callback.onSuccess(new Beacon(new JSONObject(body)));

                                } catch (JSONException e) {
                                    Log.e(TAG, "Failed to render returned JSON into Beacon", e);
                                    callback.onFailure();
                                }
                                break;
                            case 403:
                                callback.onSuccess(new Beacon(apiBeacon.getType(), apiBeacon.getId(), Beacon.NOT_AUTHORIZED, apiBeacon.getRssi()));
                                break;
                            case 404:
                                callback.onSuccess(new Beacon(apiBeacon.getType(), apiBeacon.getId(), Beacon.UNREGISTERED, apiBeacon.getRssi()));
                                break;
                            default:
                                Log.e(TAG, "Unhandled beacon service response: " + response);
                                callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName());
    }
}
