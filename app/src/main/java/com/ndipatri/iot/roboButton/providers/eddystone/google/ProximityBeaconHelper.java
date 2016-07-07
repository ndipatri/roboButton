package com.ndipatri.iot.roboButton.providers.eddystone.google;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.support.annotation.Nullable;
import android.util.Base64;

import com.google.android.gms.auth.GoogleAuthException;
import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.AuthenticationActivity;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.AttachmentInfo;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.BatchDeleteResponse;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.GetForObservedRequest;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.GetForObservedResponse;
import com.ndipatri.iot.roboButton.providers.eddystone.google.models.ListNamespacesResponse;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.joda.time.DateTime;

import java.io.IOException;
import java.io.InvalidClassException;
import java.util.HashMap;
import java.util.Map;

import retrofit2.Callback;
import retrofit2.Response;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class ProximityBeaconHelper {

    private static RoboLogger Log = new RoboLogger(ProximityBeaconHelper.class);

    private static Optional<String> namespace = Optional.absent();

    private BusProvider bus;

    private ButtonDao buttonDao;

    private BeaconDao beaconDao;

    public interface ProximityBeaconCallback<T> {
        void onAuthFailure();
        void onFailure(Throwable t);
        void onSuccess(@Nullable T responseObject);
    }

    protected final ProximityBeaconProvider proximityBeaconProvider;

    // NJD TODO - Attachment data is only cached for 1 minute for now...
    protected AttachmentCache attachmentCache = new AttachmentCache(1 * 60 * 1000);

    public ProximityBeaconHelper(final ProximityBeaconProvider proximityBeaconProvider,
                                 final BusProvider bus,
                                 final ButtonDao buttonDao,
                                 final BeaconDao beaconDao) {
        this.proximityBeaconProvider = proximityBeaconProvider;
        this.bus = bus;
        this.buttonDao = buttonDao;
        this.beaconDao = beaconDao;
    }

    /**
     * Declares that the given Activity will be making ProximityAPI calls that require
     * authentication.  It's best to bug user for authentication only when a specific Activity
     * requires it.
     *
     * Activities that will be calling methods on this helper that require user account
     * authorization should first call this method.
     */
    public void redirectToAuthenticationActivityIfNecessary() {

        // A token has yet to be created for a given Google Account.  This requires
        // user interaction so do that now...
        if (!RBApplication.getInstance().hasGoogleAccountForOAuth()) {
            Intent intent = new Intent(RBApplication.getInstance().getApplicationContext(), AuthenticationActivity.class);
            RBApplication.getInstance().getApplicationContext().startActivity(intent);
        }
    }

    /**
     * This updates this beacon's description in the Google Cloud (using Proximity API)
     *
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param description
     * @param callback
     */
    public void updateBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                        final String description,
                                        final ProximityBeaconCallback<Void> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        new GetTokenTask(RBApplication.getInstance().getGoogleAccountForOAuth(), new GetTokenTask.GetTokenListener() {
            @Override
            public void onAuthFailure(Exception ex) {
                RBApplication.getInstance().clearGoogleAccountForOAuth();
                callback.onAuthFailure();
            }

            @Override
            public void onSuccess(final String googleAccountToken) {

                initializeProximityAPIForBeacon(googleAccountToken, apiBeacon, new Callback<Void>() {
                    @Override
                    public void onFailure(Throwable t) {
                        Log.e("ProximityAPI: Exception while updating beacon description.", t);
                        callback.onFailure(t);
                    }

                    @Override
                    public void onResponse(Response<Void> response) {
                        Log.d("ProximityAPI: Attaching Description '" + description + "' to Beacon...");

                        // Ok before we can update our beacon, we have to retrieve the attachment object (which may or may not be cached)
                        retrieveAttachment(eddystoneBeacon,
                                new ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                                    @Override
                                    public void onFailure(Throwable t) {
                                        Log.e("ProximityAPI: Failed to retrieve attachment.");
                                        callback.onFailure(t);
                                    }

                                    @Override
                                    public void onAuthFailure() {
                                        callback.onAuthFailure();
                                    }

                                    @Override
                                    public void onSuccess(Optional<BeaconAttachment> attachment) {
                                        final BeaconAttachment attachmentToUpdate;
                                        if (attachment.isPresent()) {
                                            attachmentToUpdate = attachment.get();
                                        } else {
                                            attachmentToUpdate = new BeaconAttachment();
                                        }
                                        attachmentToUpdate.setBeaconDescription(description);

                                        createAttachment(googleAccountToken,
                                                apiBeacon,
                                                namespace.get(),
                                                "string",
                                                attachmentToUpdate,
                                                new ProximityBeaconCallback<Void>() {
                                                    @Override
                                                    public void onFailure(Throwable t) {
                                                        callback.onFailure(t);
                                                    }

                                                    @Override
                                                    public void onAuthFailure() {
                                                        callback.onAuthFailure();
                                                    }

                                                    @Override
                                                    public void onSuccess(@Nullable Void responseObject) {

                                                        // We're going to make the assumption that since we got a
                                                        // success back, we do NOT need to retrieve this data from
                                                        // the very same Proximity API.. We'll assume the data exists.
                                                        eddystoneBeacon.setDescription(description);
                                                        beaconDao.putNearbyBeacon(eddystoneBeacon);
                                                        attachmentCache.cacheAttachment(apiBeacon, attachmentToUpdate);

                                                        bus.post(new BeaconFoundEvent(eddystoneBeacon));

                                                        callback.onSuccess(null);
                                                    }
                                                });
                                    }
                                });
                    }
                });
            }
        }).execute();
    }

    /**
     * This updates this beacon's range in the Google Cloud (using Proximity API)
     *
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param range
     * @param callback
     */
    // NJD TODO - Need to consolidate with 'updateBeaconDescription()' above.. Builder pattern?
    public void updateBeaconRange(final EddystoneBeacon eddystoneBeacon,
                                  final int range,
                                  final ProximityBeaconCallback<Void> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        new GetTokenTask(RBApplication.getInstance().getGoogleAccountForOAuth(), new GetTokenTask.GetTokenListener() {
            @Override
            public void onAuthFailure(Exception ex) {
                RBApplication.getInstance().clearGoogleAccountForOAuth();
                callback.onAuthFailure();
            }

            @Override
            public void onSuccess(final String googleAccountToken) {

                initializeProximityAPIForBeacon(googleAccountToken, apiBeacon, new Callback<Void>() {
                    @Override
                    public void onFailure(Throwable t) {
                        Log.e("ProximityAPI: Exception while updating beacon range.", t);
                        callback.onFailure(t);
                    }

                    @Override
                    public void onResponse(Response<Void> response) {
                        Log.d("ProximityAPI: Attaching Range '" + range + "' to Beacon...");

                        // Ok before we can update our beacon, we have to retrieve the attachment object (which may or may not be cached)
                        retrieveAttachment(eddystoneBeacon,
                                new ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                                    @Override
                                    public void onFailure(Throwable t) {
                                        Log.e("ProximityAPI: Failed to retrieve attachment.");
                                        callback.onFailure(t);
                                    }

                                    @Override
                                    public void onAuthFailure() {
                                        callback.onAuthFailure();
                                    }

                                    @Override
                                    public void onSuccess(Optional<BeaconAttachment> attachment) {
                                        final BeaconAttachment attachmentToUpdate;
                                        if (attachment.isPresent()) {
                                            attachmentToUpdate = attachment.get();
                                        } else {
                                            attachmentToUpdate = new BeaconAttachment();
                                        }
                                        attachmentToUpdate.setBeaconRange(range);

                                        createAttachment(googleAccountToken,
                                                apiBeacon,
                                                namespace.get(),
                                                "string",
                                                attachmentToUpdate,
                                                new ProximityBeaconCallback<Void>() {
                                                    @Override
                                                    public void onFailure(Throwable t) {
                                                        callback.onFailure(t);
                                                    }

                                                    @Override
                                                    public void onAuthFailure() {
                                                        callback.onAuthFailure();
                                                    }

                                                    @Override
                                                    public void onSuccess(@Nullable Void responseObject) {

                                                        // We're going to make the assumption that since we got a
                                                        // success back, we do NOT need to retrieve this data from
                                                        // the very same Proximity API.. We'll assume the data exists.
                                                        eddystoneBeacon.setDistanceThreshold(range);
                                                        beaconDao.putNearbyBeacon(eddystoneBeacon);
                                                        attachmentCache.cacheAttachment(apiBeacon, attachmentToUpdate);

                                                        bus.post(new BeaconFoundEvent(eddystoneBeacon));

                                                        callback.onSuccess(null);
                                                    }
                                                });
                                    }
                                });
                    }
                });
            }
        }).execute();
    }

    /**
     * This updates this button's description in the Google Cloud (using Proximity API)
     * <p>
     * This information is associated with the given beacon.
     * <p>
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param description
     * @param callback
     */
    public void updateButtonDescription(final EddystoneBeacon eddystoneBeacon,
                                        final String description,
                                        final Button button,
                                        final ProximityBeaconCallback<Void> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        new GetTokenTask(RBApplication.getInstance().getGoogleAccountForOAuth(), new GetTokenTask.GetTokenListener() {
            @Override
            public void onAuthFailure(Exception ex) {
                RBApplication.getInstance().clearGoogleAccountForOAuth();
                callback.onAuthFailure();
            }

            @Override
            public void onSuccess(final String googleAccountToken) {

                initializeProximityAPIForBeacon(googleAccountToken, apiBeacon, new Callback<Void>() {
                    @Override
                    public void onFailure(Throwable t) {
                        callback.onFailure(t);
                    }

                    @Override
                    public void onResponse(Response<Void> response) {
                        Log.d("ProximityAPI: Attaching Description '" + description + "' to Button '" + button.getId() + "' ...");

                        // Ok before we can update our beacon, we have to retrieve the attachment object (which may or may not be cached)
                        retrieveAttachment(eddystoneBeacon,
                                new ProximityBeaconCallback<Optional<BeaconAttachment>>() {
                                    @Override
                                    public void onFailure(Throwable t) {
                                        callback.onFailure(t);
                                    }

                                    @Override
                                    public void onAuthFailure() {
                                        callback.onAuthFailure();
                                    }

                                    @Override
                                    public void onSuccess(Optional<BeaconAttachment> attachment) {

                                        BeaconAttachment attachmentToUpdate;
                                        if (attachment.isPresent()) {
                                            attachmentToUpdate = attachment.get();
                                        } else {
                                            attachmentToUpdate = new BeaconAttachment();
                                            attachmentToUpdate.setBeaconDescription("");
                                        }

                                        attachmentToUpdate.setButtonDescription(button.getId(), description);

                                        createAttachment(googleAccountToken,
                                                apiBeacon,
                                                namespace.get(),
                                                "string",
                                                attachmentToUpdate,
                                                new ProximityBeaconCallback<Void>() {
                                                    @Override
                                                    public void onFailure(Throwable t) {
                                                        callback.onFailure(t);
                                                    }

                                                    @Override
                                                    public void onAuthFailure() {
                                                        callback.onAuthFailure();
                                                    }

                                                    @Override
                                                    public void onSuccess(@Nullable Void responseObject) {

                                                        // We update this now and save new value to our persistence layer.  Presumably, this persistence
                                                        // layer will be loaded with this cloud data upon initial button discovery elsewhere.
                                                        button.setName(description);
                                                        buttonDao.createOrUpdateButton(button);
                                                        postButtonUpdatedEvent(button.getId());

                                                        callback.onSuccess(null);
                                                    }
                                                });
                                    }
                                });
                    }
                });
            }
        }).execute();
    }

    protected void postButtonUpdatedEvent(final String buttonId) {
        new Handler(RBApplication.getInstance().getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new ButtonUpdatedEvent(buttonId));
            }
        });
    }

    /**
     * This does not require the user to authorize with their google account.  Any user can retrieve
     * attachment information.
     *
     * A timed-cache is used here so multiple calls can be made in a short period of time.
     *
     * @param eddystoneBeacon
     * @param callback
     */
    public void retrieveAttachment(final EddystoneBeacon eddystoneBeacon,
                                   final ProximityBeaconCallback<Optional<BeaconAttachment>> callback) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {
            callback.onSuccess(cachedAttachment);
            return;
        } else {

            final GetForObservedRequest getForObservedRequest = new GetForObservedRequest();
            getForObservedRequest.namespacedTypes = ImmutableList.of("*");
            getForObservedRequest.observations = ImmutableList.of(new GetForObservedRequest.Observation(apiBeacon.advertisedId));

            proximityBeaconProvider.getForObserved(
                    new Callback<GetForObservedResponse>() {

                        @Override
                        public void onFailure(Throwable t) {
                            Log.e("Exception while fetching attachments", t);
                            callback.onFailure(t);
                        }

                        @Override
                        public void onResponse(Response<GetForObservedResponse> response) {
                            if (response.isSuccess()) {
                                GetForObservedResponse getForObservedResponse = response.body();
                                if (getForObservedResponse.beacons != null &&
                                        getForObservedResponse.beacons.size() > 0 &&
                                        null != getForObservedResponse.beacons.get(0).attachments) {

                                    String data = getForObservedResponse.beacons.get(0).attachments.get(0).data;

                                    byte[] attachmentBytes = android.util.Base64.decode(data, android.util.Base64.DEFAULT);

                                    boolean corruptAttachment = false;
                                    BeaconAttachment attachment = null;
                                    try {
                                        attachment = BeaconAttachment.renderFromBytes(attachmentBytes);
                                    } catch (InvalidClassException e) {
                                        Log.e("Exception while fetching attachments (corruption)", e);
                                        // This means the attachment is dead to us, so delete it...
                                        corruptAttachment = true;
                                    } catch (ClassNotFoundException e) {
                                        Log.e("Exception while fetching attachments (corruption)", e);
                                        // This means the attachment is dead to us, so delete it...
                                        corruptAttachment = true;
                                    } catch (IOException e) {
                                        Log.e("Exception while fetching attachments", e);
                                        callback.onFailure(null);
                                        return;
                                    }

                                    if (corruptAttachment && RBApplication.getInstance().hasGoogleAccountForOAuth()) {

                                        new GetTokenTask(RBApplication.getInstance().getGoogleAccountForOAuth(), new GetTokenTask.GetTokenListener() {
                                            @Override
                                            public void onAuthFailure(Exception ex) {
                                                // User might not be authorized and so might not able to repair
                                                // broken attachment... ignore
                                                Log.e("Corrupt attachment, but not going to bother user about this.");
                                            }

                                            @Override
                                            public void onSuccess(String googleAccountToken) {

                                                proximityBeaconProvider.batchDeleteAttachments(
                                                        new Callback<BatchDeleteResponse>() {

                                                            @Override
                                                            public void onFailure(Throwable t) {
                                                                callback.onFailure(t);
                                                            }

                                                            @Override
                                                            public void onResponse(Response<BatchDeleteResponse> response) {
                                                                if (response.isSuccess()) {
                                                                    Log.e("ProximityAPI: Cleared out bad attachment.");
                                                                    callback.onSuccess(Optional.<BeaconAttachment>absent());
                                                                } else {
                                                                    Log.e("ProximityAPI: Failed to delete bad attachments.");
                                                                    callback.onFailure(null);
                                                                }
                                                            }
                                                        }, apiBeacon.getBeaconName(), googleAccountToken);

                                            }
                                        }).execute();
                                    } else {
                                        attachmentCache.cacheAttachment(apiBeacon, attachment);
                                        callback.onSuccess(Optional.of(attachment));
                                    }
                                } else {
                                    Log.e("ProximityAPI: Empty attachment.");
                                    callback.onSuccess(Optional.<BeaconAttachment>absent());
                                }
                            } else {
                                Log.e("ProximityAPI: Failed to retrieve description.");
                                callback.onFailure(null);
                            }
                        }
                    }, getForObservedRequest);
        }
    }

    /**
     * We lazy-initialize and register any beacons we encounter.  They do not need provisioning
     * ahead of time.
     *
     * Requires user google account to be authorized. We assume this has already been
     * done.
     *
     * @param apiBeacon
     * @param callback
     */
    protected void initializeProximityAPIForBeacon(final String googleAccountToken,
                                                   final Beacon apiBeacon,
                                                   final Callback<Void> callback) {

        if (!namespace.isPresent()) {

            proximityBeaconProvider.listNamespaces(new Callback<ListNamespacesResponse>() {
                @Override
                public void onResponse(Response<ListNamespacesResponse> response) {
                    if (response.isSuccess()) {
                        String namespaceValue = (response.body().namespaces).get(0).namespaceName;
                        if (namespaceValue.startsWith("namespaces/")) {
                            namespaceValue = namespaceValue.substring("namespaces/".length());
                        }

                        ProximityBeaconHelper.namespace = Optional.of(namespaceValue);
                        registerAndActivateBeaconIfNecessary(googleAccountToken, apiBeacon, callback);
                    }
                }

                @Override
                public void onFailure(Throwable t) {
                    Log.d("Since we couldn't retrieve project namespace, we cannot support attachments.");
                    callback.onFailure(null);
                }
            }, googleAccountToken);
        } else {
            registerAndActivateBeaconIfNecessary(googleAccountToken, apiBeacon, callback);
        }
    }

    protected void registerAndActivateBeaconIfNecessary(final String googleAccountToken,
                                                        final Beacon apiBeacon,
                                                        final Callback<Void> callback) {

        proximityBeaconProvider.getBeacon(new Callback<Beacon>() {
            @Override
            public void onResponse(Response<Beacon> response) {
                if (response.isSuccess()) {
                    Beacon retrievedBeacon = response.body();

                    if (retrievedBeacon.status.equals(Beacon.STATUS_INACTIVE)) {

                        proximityBeaconProvider.activateBeacon(new Callback<Void>() {
                            @Override
                            public void onResponse(Response<Void> response) {
                                if (response.isSuccess()) {
                                    callback.onResponse(null);
                                } else {
                                    callback.onFailure(null);
                                }
                            }

                            @Override
                            public void onFailure(Throwable t) {
                                callback.onFailure(null);
                            }
                        }, apiBeacon.getBeaconName(), googleAccountToken);
                    } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                               retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                        registerBeacon(googleAccountToken, callback, apiBeacon);
                    } else if (retrievedBeacon.status.equals(Beacon.STATUS_ACTIVE)) {
                        callback.onResponse(null);
                    } else {
                        callback.onFailure(null);
                    }
                } else {
                    Log.d("Response: " + response.message());
                    // The API used to report this 'Not Found' status inside a Beacon
                    // object, but now it seems it's reported in an error message
                    // The Proximity API is obviously still in flux.
                    // And the text is sometimes 'NOT_FOUND' and sometimes 'Not Found', so look
                    // for HTTP response code.
                    if (response.code() == 404) {
                        registerBeacon(googleAccountToken, callback, apiBeacon);
                    } else {
                        callback.onFailure(null);
                    }
                }
            }

            @Override
            public void onFailure(Throwable t) {
                callback.onFailure(null);
            }
        }, apiBeacon.getBeaconName(), googleAccountToken);
    }

    protected void registerBeacon(final String googleAccountToken, final Callback<Void> callback, Beacon apiBeacon) {
        proximityBeaconProvider.registerBeacon(new Callback<Beacon>() {
            @Override
            public void onResponse(Response<Beacon> response) {

                if (response.isSuccess()) {
                    Beacon retrievedBeacon = response.body();

                    proximityBeaconProvider.activateBeacon(new Callback<Void>() {
                        @Override
                        public void onResponse(Response<Void> response) {
                            if (response.isSuccess()) {
                                callback.onResponse(null);
                            } else {
                                callback.onFailure(null);
                            }
                        }

                        @Override
                        public void onFailure(Throwable t) {
                            callback.onFailure(null);
                        }
                    }, retrievedBeacon.getBeaconName(), googleAccountToken);

                } else {
                    callback.onFailure(null);
                }
            }

            @Override
            public void onFailure(Throwable t) {
                callback.onFailure(null);
            }
        }, apiBeacon, googleAccountToken);
    }

    protected void createAttachment(final String googleAccountToken,
                                    final Beacon apiBeacon,
                                    final String namespace,
                                    final String type,
                                    final BeaconAttachment beaconAttachment,
                                    final ProximityBeaconCallback<Void> callback) {

        final AttachmentInfo attachment = new AttachmentInfo();
        try {
            attachment.namespacedType = String.format("%s/%s", namespace, type);
            byte[] beaconAttachmentBytes = beaconAttachment.convertToBytes();
            attachment.data = Base64.encodeToString(beaconAttachmentBytes, Base64.NO_WRAP);
        } catch (IOException e) {
            Log.e("Unable to serialize BeaconAttachment.", e);
            callback.onFailure(e);
            return;
        }

        Log.d("Creating beacon attachment '" + beaconAttachment + "'.");

        // The API isn't CRUD for attachments.  There is no way to update an attachment.  You can only create, delete, list.
        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
        proximityBeaconProvider.batchDeleteAttachments(
                new Callback<BatchDeleteResponse>() {

                    @Override
                    public void onFailure(Throwable t) {
                        callback.onFailure(t);
                    }

                    @Override
                    public void onResponse(Response<BatchDeleteResponse> response) {
                        if (response.isSuccess()) {

                            proximityBeaconProvider.createAttachment(
                                    new Callback<AttachmentInfo>() {
                                        @Override
                                        public void onFailure(Throwable t) {
                                            callback.onFailure(t);
                                        }

                                        @Override
                                        public void onResponse(Response<AttachmentInfo> response) {
                                            if (response.isSuccess()) {
                                                AttachmentInfo createdAttachment = response.body();

                                                int createdAttachmentBytes = createdAttachment.data.length();

                                                Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");
                                                callback.onSuccess(null);

                                            } else {
                                                Log.e("ProximityAPI: Failed to attach description.");
                                                callback.onFailure(null);
                                            }
                                        }
                                    }, attachment, apiBeacon.getBeaconName(), googleAccountToken);


                        } else {
                            Log.e("ProximityAPI: Failed to delete existing attachments.");
                            callback.onFailure(null);
                        }
                    }
                }, apiBeacon.getBeaconName(), googleAccountToken);
    }

    private class AttachmentCache {

        protected long attachmentLifeMillis;

        public AttachmentCache(long attachmentLifeMillis)  {
            this.attachmentLifeMillis = attachmentLifeMillis;
        }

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
                if (DateTime.now().getMillis() - timedAttachment.timestamp < attachmentLifeMillis) {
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
}
