package com.ndipatri.roboButton.providers.eddystone.google;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.support.annotation.Nullable;
import android.util.Log;

import com.google.android.apps.common.testing.deps.guava.io.BaseEncoding;
import com.google.common.base.Optional;
import com.ndipatri.roboButton.activities.AuthenticationActivity;
import com.ndipatri.roboButton.models.BeaconAttachment;
import com.ndipatri.roboButton.models.EddystoneBeacon;
import com.ndipatri.roboButton.providers.eddystone.google.models.Beacon;
import com.squareup.okhttp.Callback;
import com.squareup.okhttp.Request;
import com.squareup.okhttp.Response;

import org.joda.time.DateTime;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.StreamCorruptedException;
import java.util.HashMap;
import java.util.Map;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class ProximityBeaconHelper {

    private static final String TAG = ProximityBeaconHelper.class.getCanonicalName();

    private static Optional<String> namespace = Optional.absent();

    private String googleAccountToken;

    public interface ProximityBeaconCallback<T> {
        void onFailure();

        void onSuccess(@Nullable T responseObject);
    }

    protected final ProximityBeaconProvider proximityBeaconProvider;

    protected AttachmentCache attachmentCache = new AttachmentCache();

    public ProximityBeaconHelper(final ProximityBeaconProvider proximityBeaconProvider) {
        this.proximityBeaconProvider = proximityBeaconProvider;
    }

    /**
     * Declares that the given Activity will be making ProximityAPI calls that require
     * authentication.  It's best to bug user for authentication only when a specific Activity
     * requires it.
     */
    public boolean requiresProximityAPIAuthentication(Activity activity) {
        if (null == googleAccountToken) {
            Intent intent = new Intent(activity, AuthenticationActivity.class);
            activity.startActivity(intent);

            return false;
        } else {
            return true;
        }
    }

    /**
     * This retrieves this beacon's description from the Google Cloud (using Proximity API).
     * <p>
     * The callback's onSuccess() method is only called if a non-empty description is actually retrieved.
     * <p>
     * This method assumes the beacon is registered; if not, certainly no attachments will exist anyway.
     *
     * @param eddystoneBeacon
     * @param callback
     */
    public void retrieveBeaconAttachment(final EddystoneBeacon eddystoneBeacon,
                                         final ProximityBeaconCallback<Optional<BeaconAttachment>> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {
            callback.onSuccess(cachedAttachment);
            return;

        } else {

            initializeProximityAPIForBeacon(apiBeacon, new ProximityBeaconCallback<Void>() {
                @Override
                public void onFailure() {
                    callback.onFailure();
                }

                @Override
                public void onSuccess(@Nullable Void responseObject) {
                    Log.d(TAG, "ProximityAPI: Retrieving Description for Beacon...");
                    retrieveAttachment(apiBeacon,
                            namespace.get(),
                            "string",
                            callback);
                }
            });
        }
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

        initializeProximityAPIForBeacon(apiBeacon, new ProximityBeaconCallback<Void>() {
            @Override
            public void onFailure() {
                callback.onFailure();
            }

            @Override
            public void onSuccess(@Nullable Void responseObject) {
                Log.d(TAG, "ProximityAPI: Attaching Description '" + description + "' to Beacon...");

                // Ok before we can update our beacon, we have to retrieve the attachment object (which may or may not be cached)
                retrieveAttachment(apiBeacon,
                        namespace.get(),
                        "string",
                        new ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                            @Override
                            public void onFailure() {
                                Log.e(TAG, "ProximityAPI: Failed to retrieve attachment.");
                                callback.onFailure();
                            }

                            @Override
                            public void onSuccess(Optional<BeaconAttachment> attachment) {

                                BeaconAttachment attachmentToUpdate;
                                if (attachment.isPresent()) {
                                    attachmentToUpdate = attachment.get();
                                } else {
                                    attachmentToUpdate = new BeaconAttachment();
                                }
                                attachmentToUpdate.setBeaconDescription(description);

                                createAttachment(apiBeacon,
                                        namespace.get(),
                                        "string",
                                        attachmentToUpdate,
                                        callback);
                            }
                        });
            }
        });
    }

    /**
     * This updates this button's description in the Google Cloud (using Proximity API)
     *
     * This information is associated with the given beacon.
     *
     * @param eddystoneBeacon
     * @param description
     * @param callback
     */
    public void updateButtonDescription(final EddystoneBeacon eddystoneBeacon,
                                        final String description,
                                        final String buttonMacAddress,
                                        final ProximityBeaconCallback<String> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        initializeProximityAPIForBeacon(apiBeacon, new ProximityBeaconCallback<Void>() {
            @Override
            public void onFailure() {
                callback.onFailure();
            }

            @Override
            public void onSuccess(@Nullable Void responseObject) {
                Log.d(TAG, "ProximityAPI: Attaching Description '" + description + "' to Button '" + buttonMacAddress + "' ...");

                // Ok before we can update our beacon, we have to retrieve the attachment object (which may or may not be cached)
                retrieveAttachment(apiBeacon,
                        namespace.get(),
                        "string",
                        new ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                            @Override
                            public void onFailure() {
                                callback.onFailure();
                            }

                            @Override
                            public void onSuccess(Optional<BeaconAttachment> attachment) {

                                if (attachment.isPresent()) {
                                    attachment.get().setButtonDescription(buttonMacAddress, description);

                                    createAttachment(apiBeacon,
                                            namespace.get(),
                                            "string",
                                            attachment.get(),
                                            callback);
                                }
                            }
                        });
            }
        });
    }

    protected void initializeProximityAPIForBeacon(final Beacon apiBeacon,
                                                   final ProximityBeaconCallback<Void> callback) {
        if (!namespace.isPresent()) {
            retrieveProjectNamespace(new ProximityBeaconCallback<String>() {
                        @Override
                        public void onFailure() {
                            Log.d(TAG, "Since we couldn't retrieve project namespace, we cannot support attachments.");
                        }

                        @Override
                        public void onSuccess(String namespace) {
                            ProximityBeaconHelper.namespace = Optional.of(namespace);
                            registerAndActivateBeaconIfNecessary(apiBeacon, callback);
                        }
                    });

        } else {
            registerAndActivateBeaconIfNecessary(apiBeacon, callback);
        }
    }

    protected void registerAndActivateBeaconIfNecessary(final Beacon apiBeacon,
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

    protected void createAttachment(final Beacon apiBeacon,
                                    final String namespace,
                                    final String type,
                                    final BeaconAttachment beaconAttachment,
                                    final ProximityBeaconCallback<String> callback) {

        final int attachmentLengthInBytes;

        final JSONObject attachmentJSONObject;
        try {
            byte[] beaconAttachmentBytes = beaconAttachment.convertToBytes();
            attachmentLengthInBytes = beaconAttachmentBytes.length;
            attachmentJSONObject = new JSONObject().put("namespacedType", String.format("%s/%s", namespace, type))
                    .put("data", BaseEncoding.base64().encode(beaconAttachmentBytes));
        } catch (JSONException e) {
            Log.e(TAG, "Invalid attachment data.", e);
            callback.onFailure();
            return;
        } catch (IOException e) {
            Log.e(TAG, "Unable to serialize BeaconAttachment.", e);
            callback.onFailure();
            return;
        }

        // The API isn't CRUD for attachments.  There is no way to update an attachment.  You can only create, delete, list.
        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
        proximityBeaconProvider.batchDeleteAttachments(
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
                            Log.d(TAG, "ProximityAPI: Delete all existing attachments.");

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
                                                Log.d(TAG, "ProximityAPI: Assigned attachment with value length '" + attachmentLengthInBytes + "'.");
                                                callback.onSuccess(Integer.toString(attachmentLengthInBytes));

                                            } else {
                                                Log.e(TAG, "ProximityAPI: Failed to attach description.");
                                                callback.onFailure();
                                            }
                                        }
                                    }, apiBeacon.getBeaconName(), attachmentJSONObject, googleAccountToken);


                        } else {
                            Log.e(TAG, "ProximityAPI: Failed to attach description.");
                            callback.onFailure();
                        }
                    }
                }, apiBeacon.getBeaconName(), googleAccountToken);
    }

    protected void retrieveAttachment(final Beacon apiBeacon,
                                      final String namespace,
                                      final String type,
                                      final ProximityBeaconCallback<Optional<BeaconAttachment>> callback) {

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {
            callback.onSuccess(cachedAttachment);
            return;
        } else {
            proximityBeaconProvider.listAttachments(
                    new Callback() {
                        @Override
                        public void onFailure(Request request, IOException e) {
                            Log.e(TAG, "ProximityAPI: Failed to retrieve attachment.", e);
                            callback.onFailure();
                        }

                        @Override
                        public void onResponse(Response response) throws IOException {
                            String body = response.body().string();
                            Log.d(TAG, "ProximityAPI: ListAttachments Response body (" + body + ").");

                            if (response.isSuccessful()) {
                                try {
                                    JSONObject json = new JSONObject(body);
                                    if (json.length() == 0) {  // No attachment data
                                        Log.e(TAG, "No attachments found");
                                        callback.onSuccess(Optional.<BeaconAttachment>absent());
                                    }
                                    JSONArray attachments = json.getJSONArray("attachments");

                                    // NJD TODO - For now, grab first.
                                    JSONObject attachmentJSONObject = attachments.getJSONObject(0);

                                    byte[] attachmentBytes = BaseEncoding.base64().decode(attachmentJSONObject.getString("data"));

                                    BeaconAttachment attachment = BeaconAttachment.renderFromBytes(attachmentBytes);

                                    attachmentCache.cacheAttachment(apiBeacon, attachment);

                                    callback.onSuccess(Optional.of(attachment));

                                } catch (JSONException e) {
                                    Log.e(TAG, "Exception in fetching attachments", e);
                                    callback.onFailure();
                                } catch (StreamCorruptedException see) {
                                    Log.e(TAG, "Exception while rendering retrieved attachment into a BeaconAttachment.", see);

                                    // In this case, the attachment exists, it just cannot be rendered.  So we should delete
                                    // it.
                                    proximityBeaconProvider.batchDeleteAttachments(
                                            new Callback() {
                                                @Override
                                                public void onFailure(Request request, IOException e) {
                                                    Log.d(TAG, "ProximityAPI: Failed to delete corrupt attachment.");
                                                }

                                                @Override
                                                public void onResponse(Response response) throws IOException {
                                                    Log.d(TAG, "ProximityAPI: Successfully deleted corrupt attachment.");
                                                }
                                            }, apiBeacon.getBeaconName(), googleAccountToken);
                                    callback.onFailure();
                                } catch (IOException e) {
                                    Log.e(TAG, "Exception while rendering retrieved attachment into a BeaconAttachment.", e);
                                    callback.onFailure();
                                } catch (ClassNotFoundException e) {
                                    Log.e(TAG, "Exception while rendering retrieved attachment into a BeaconAttachment.", e);
                                    callback.onFailure();
                                }
                            } else {
                                Log.e(TAG, "Failed to retrieve attachments");
                                callback.onFailure();
                            }
                        }
                    }, apiBeacon.getBeaconName(), namespace, type, googleAccountToken);
        }
    }

    /**
     * NJD - I couldn't get this implementation (getForObserved) to work.  It didnt' like the API key I was sending.  I also
     * tried including the OAuth header.
     * <p>
     * ri.roboButton.providers.eddystone.google.ProximityBeaconHelper: ProximityAPI: GetForObserved Response body ({
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:   "error": {
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:     "code": 403,
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:     "message": "The supplied API key is not configured for use from this Android app.",
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:     "status": "PERMISSION_DENIED",
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:     "details": [
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:       {
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:         "@type": "type.googleapis.com/google.rpc.Help",
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:         "links": [
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:           {
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:             "description": "Google developer console API key",
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:             "url": "https://console.developers.google.com/project/300271318624/apiui/credential"
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:           }
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:         ]
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:       }
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:     ]
     * 12-05 21:07:07.583 16728-16728/com.ndipatri.roboButton D/com.ndipatri.roboButton.providers.eddystone.google.ProximityBeaconHelper:   }
     * <p>
     * <p>
     * <p>
     * <p>
     * protected void retrieveAttachment(final Beacon apiBeacon, final String namespace, final String type, final ProximityBeaconCallback<String> callback) {
     * <p>
     * final JSONObject attachmentRequestJSONObject;
     * try {
     * <p>
     * // build observed array
     * JSONObject observation = new JSONObject();
     * JSONObject advertisedId = new JSONObject()
     * .put("type", "EDDYSTONE")
     * .put("id", BaseEncoding.base64().encode(apiBeacon.getId()));
     * observation.put("advertisedId", advertisedId);
     * <p>
     * attachmentRequestJSONObject = new JSONObject().put("observations", new JSONArray().put(observation))
     * .put("namespacedTypes", new JSONArray().put(namespace + "/" + type));
     * <p>
     * } catch (JSONException e) {
     * Log.e(TAG, "Could not render attachment request body.", e);
     * callback.onFailure();
     * return;
     * }
     * <p>
     * proximityBeaconProvider.getForObserved(
     * new Callback() {
     *
     * @Override public void onFailure(Request request, IOException e) {
     * Log.e(TAG, "ProximityAPI: Failed to retrieve attachment.", e);
     * callback.onFailure();
     * }
     * @Override public void onResponse(Response response) throws IOException {
     * String body = response.body().string();
     * Log.d(TAG, "ProximityAPI: GetForObserved Response body (" + body + ").");
     * if (response.isSuccessful()) {
     * try {
     * JSONObject json = new JSONObject(body);
     * if (json.length() == 0) {  // No attachment data
     * Log.d(TAG, "No description attachment found.");
     * callback.onFailure();
     * } else {
     * JSONArray attachments = json.getJSONArray("attachments");
     * for (int i = 0; i < attachments.length(); i++) {
     * JSONObject attachment = attachments.getJSONObject(i);
     * <p>
     * callback.onSuccess(attachment.getString("data"));
     * }
     * }
     * } catch (JSONException e) {
     * Log.e(TAG, "JSONException in fetching attachments", e);
     * callback.onFailure();
     * }
     * } else {
     * Log.e(TAG, "ProximityAPI: Failed to retrieve description.");
     * callback.onFailure();
     * }
     * }
     * }, attachmentRequestJSONObject);
     * }
     **/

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
                }, googleAccountToken);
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
                }, apiBeacon.getBeaconName(), googleAccountToken);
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
                }, apiBeacon.getBeaconName(), googleAccountToken);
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
                }, apiBeaconJson, googleAccountToken);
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
                }, apiBeacon.getBeaconName(), googleAccountToken);
    }

    private class AttachmentCache {

        private long ATTACHMENT_LIFE_MILLIS = 1 * 60 * 1000;

        private class TimedAttachment {
            BeaconAttachment attachment;
            Long timestamp;

            public TimedAttachment(BeaconAttachment attachment) {
                this.attachment = attachment;
                this.timestamp = DateTime.now().getMillis();
            }
        }

        private Map<String, TimedAttachment> attachmentCache = new HashMap<>();

        public void cacheAttachment(final Beacon apiBeacon, final BeaconAttachment attachment) {
            attachmentCache.put(generateKey(apiBeacon), new TimedAttachment(attachment));
        }

        public Optional<BeaconAttachment> getAttachment(final Beacon apiBeacon) {

            String beaconKey = generateKey(apiBeacon);

            BeaconAttachment cachedAttachment = null;

            TimedAttachment timedAttachment = attachmentCache.get(beaconKey);
            if (null != timedAttachment) {
                if (DateTime.now().getMillis() - timedAttachment.timestamp < ATTACHMENT_LIFE_MILLIS) {
                    cachedAttachment = timedAttachment.attachment;
                } else {
                    attachmentCache.remove(beaconKey);
                }
            }

            return Optional.fromNullable(cachedAttachment);
        }

        private String generateKey(final Beacon apiBeacon) {
            return apiBeacon.getBeaconName();
        }
    }

    public void setGoogleAccountToken(final String googleAccountToken) {
        Log.d(TAG, "Registered new token '" + googleAccountToken + "'.");
        this.googleAccountToken = googleAccountToken;
    }
}
