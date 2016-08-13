package com.ndipatri.iot.roboButton.providers.eddystone.google;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.databinding.ObservableList;
import android.os.Handler;
import android.support.annotation.NonNull;
import android.support.annotation.Nullable;
import android.util.Base64;

import com.google.android.gms.auth.GoogleAuthException;
import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.AbstractScheduledService;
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
import java.security.InvalidParameterException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;

import retrofit2.Callback;
import retrofit2.Response;
import rx.Observable;
import rx.Subscriber;
import rx.android.schedulers.AndroidSchedulers;
import rx.functions.Action1;
import rx.functions.Func1;
import rx.schedulers.Schedulers;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class ProximityBeaconHelper {

    private static RoboLogger Log = new RoboLogger(ProximityBeaconHelper.class);

    private static final String OAUTH_SCOPE_PROXIMITY =
            "oauth2:https://www.googleapis.com/auth/userlocation.beacon.registry";

    private Observable<String> namespaceObservable;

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
    public void redirectToAuthenticationActivityIfNecessary(Context activity) {

        // A token has yet to be created for a given Google Account.  This requires
        // user interaction so do that now...
        if (!RBApplication.getInstance().hasGoogleAccountForOAuth()) {
            Intent intent = new Intent(activity, AuthenticationActivity.class);
            activity.startActivity(intent);
        }
    }

    public Observable<String> getOAuthToken() {
        return Observable.create(new Observable.OnSubscribe<String>() {
            @Override
            public void call(Subscriber<? super String> subscriber) {

                String selectedGoogleAccount = RBApplication.getInstance().getGoogleAccountForOAuth()

                String oauthToken = null;
                try {
                    Log.d("Retrieving Google OAuth token for Account '" + selectedGoogleAccount + "'...");
                    oauthToken = GoogleAuthUtil.getToken(RBApplication.getInstance().getApplicationContext(),
                            selectedGoogleAccount,
                            OAUTH_SCOPE_PROXIMITY);

                    if (null == oauthToken) {
                        Log.e("Retrieved null OAuth token.");
                        RBApplication.getInstance().clearGoogleAccountForOAuth();
                        subscriber.onError(new InvalidParameterException());
                    }
                } catch (Exception ex) {
                    Log.e("Exception retrieving OAuth token.", ex);

                    RBApplication.getInstance().clearGoogleAccountForOAuth();
                    subscriber.onError(ex);
                }

                subscriber.onNext(oauthToken);
                subscriber.onCompleted();
            }
        })
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    protected Observable<String> getNamespace() {

        if (null == namespaceObservable) {

            namespaceObservable = getOAuthToken()
                    .flatMap(new Func1<String, Observable<ListNamespacesResponse>>() {
                        @Override
                        public Observable<ListNamespacesResponse> call(String googleAccountToken) {
                            return proximityBeaconProvider.listNamespaces(googleAccountToken);
                        }
                    })
                    .flatMap(new Func1<ListNamespacesResponse, Observable<String>>() {
                        @Override
                        public Observable<String> call(ListNamespacesResponse listNamespacesResponse) {
                            String namespaceValue = (listNamespacesResponse.namespaces).get(0).namespaceName;
                            if (namespaceValue.startsWith("namespaces/")) {
                                namespaceValue = namespaceValue.substring("namespaces/".length());
                            }

                            return Observable.just(namespaceValue);

                        }
                    }).cache() // we only need to get namespace once.
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread());
        }

        return namespaceObservable;
    }


    /**
     * We lazy-initialize and register any beacons we encounter.  They do not need provisioning
     * ahead of time.
     *
     * Requires user google account to be authorized. We assume this has already been
     * done.
     *
     * @param apiBeacon
     */
    protected Observable<Beacon> initializeProximityAPIForBeacon(final Beacon apiBeacon) {

        final Observable<String> authTokenObservable = getOAuthToken().cache();

        authTokenObservable

                // Retrieve beacon using oauth token ..
                .flatMap(new Func1<String, Observable<Beacon>>() {
                        @Override
                        public Observable<Beacon> call(String googleAccountToken) {
                            return proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken);
                        }
                    })

                // Evaluate state of beacon and provision if necessary ...
                .flatMap(new Func1<Beacon, Observable<Beacon>>() {
                        @Override
                        public Observable<Beacon> call(final Beacon retrievedBeacon) {

                            if (retrievedBeacon.status.equals(Beacon.STATUS_INACTIVE)) {

                                // ... activate then return beacon
                                return authTokenObservable
                                        .flatMap(new Func1<String, Observable<Beacon>>() {
                                            @Override
                                            public Observable<Beacon> call(final String googleAccountToken) {
                                                return proximityBeaconProvider.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken)
                                                        .flatMap(new Func1<Void, Observable<Beacon>>() {
                                                            @Override
                                                            public Observable<Beacon> call(Void aVoid) {
                                                                return proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken);
                                                            }
                                                        });
                                            }
                                        });
                            } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                                       retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                                // ... register then return beacon
                                return authTokenObservable
                                        .flatMap(new Func1<String, Observable<Beacon>>() {
                                            @Override
                                            public Observable<Beacon> call(String googleAccountToken) {
                                                return proximityBeaconProvider.registerBeacon(apiBeacon, googleAccountToken);
                                            }
                                        });
                            } else if (retrievedBeacon.status.equals(Beacon.STATUS_ACTIVE)) {

                                // beacon already provisioned.. just return
                                return Observable.empty();
                            } else {
                                return Observable.error(null);
                            }
                        }
                    });
    }

    /**
    protected void registerAndActivateBeaconIfNecessary(final String googleAccountToken,
                                                        final Beacon apiBeacon) {

        proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken)
                .flatMap(new Func1<Beacon, Observable<Void>>() {
                    @Override
                    public Observable<Void> call(Beacon retrievedBeacon) {

                        if (retrievedBeacon.status.equals(Beacon.STATUS_INACTIVE)) {

                            return proximityBeaconProvider.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken);
                        } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                                retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                            return registerBeacon(googleAccountToken, apiBeacon);
                        } else if (retrievedBeacon.status.equals(Beacon.STATUS_ACTIVE)) {

                            return Observable.empty();
                        } else {

                            return Observable.error(null);
                        }
                    }
                })
                .subscribe(new Action1<Void>() {
                    @Override
                    public void call(Void aVoid) {

                    }
                }, new Action1<Throwable>() {
                    @Override
                    public void call(Throwable throwable) {
                        Log.d("Response: " + throwable);
                        // The API used to report this 'Not Found' status inside a Beacon
                        // object, but now it seems it's reported in an error message
                        // The Proximity API is obviously still in flux.
                        // And the text is sometimes 'NOT_FOUND' and sometimes 'Not Found', so look
                        // for HTTP response code.
                        // NJD TODO - need to figure out how we determine if this
                        // Throwable is because of 404...
                        boolean is404 = true;

                        if (is404) {
                            registerBeacon(googleAccountToken, apiBeacon);
                        }
                    }
                });
    }
     **/

    /**
     * This updates this beacon's description in the Google Cloud (using Proximity API)
     *
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param description
     * @param callback
     */
    public Observable updateBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                              final String description) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        getOAuthToken().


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
                                                attachmentToUpdate)
                                                .subscribe(
                                                        new Action1<AttachmentInfo>() {
                                                            @Override
                                                            public void call(AttachmentInfo attachmentInfo) {

                                                                int createdAttachmentBytes = attachmentInfo.data.length();

                                                                Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                                                                // We're going to make the assumption that since we got a
                                                                // success back, we do NOT need to retrieve this data from
                                                                // the very same Proximity API.. We'll assume the data exists.
                                                                eddystoneBeacon.setDescription(description);
                                                                beaconDao.putNearbyBeacon(eddystoneBeacon);
                                                                attachmentCache.cacheAttachment(apiBeacon, attachmentToUpdate);

                                                                bus.post(new BeaconFoundEvent(eddystoneBeacon));

                                                                callback.onSuccess(null);
                                                            }
                                                        },
                                                        new Action1<Throwable>() {

                                                            @Override
                                                            public void call(Throwable throwable) {
                                                                Log.e("ProximityAPI: Exception while updating beacon description.", t);
                                                                callback.onFailure(throwable);
                                                            }
                                                        }
                                                );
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
                                                attachmentToUpdate)
                                                .subscribe(
                                                        new Action1<AttachmentInfo>() {
                                                            @Override
                                                            public void call(AttachmentInfo attachmentInfo) {

                                                                // We're going to make the assumption that since we got a
                                                                // success back, we do NOT need to retrieve this data from
                                                                // the very same Proximity API.. We'll assume the data exists.
                                                                eddystoneBeacon.setDistanceThreshold(range);
                                                                beaconDao.putNearbyBeacon(eddystoneBeacon);
                                                                attachmentCache.cacheAttachment(apiBeacon, attachmentToUpdate);

                                                                bus.post(new BeaconFoundEvent(eddystoneBeacon));

                                                                callback.onSuccess(null);
                                                            }
                                                        },
                                                        new Action1<Throwable>() {

                                                            @Override
                                                            public void call(Throwable throwable) {
                                                                Log.e("ProximityAPI: Exception while updating beacon description.", t);
                                                                callback.onFailure(throwable);
                                                            }
                                                        }
                                                );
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
                                                attachmentToUpdate)
                                                .subscribe(
                                                        new Action1<AttachmentInfo>() {
                                                            @Override
                                                            public void call(AttachmentInfo attachmentInfo) {

                                                                // We update this now and save new value to our persistence layer.  Presumably, this persistence
                                                                // layer will be loaded with this cloud data upon initial button discovery elsewhere.
                                                                button.setName(description);
                                                                buttonDao.createOrUpdateButton(button);
                                                                postButtonUpdatedEvent(button.getId());

                                                                callback.onSuccess(null);
                                                            }
                                                        },
                                                        new Action1<Throwable>() {

                                                            @Override
                                                            public void call(Throwable throwable) {
                                                                Log.e("ProximityAPI: Exception while updating beacon description.", t);
                                                                callback.onFailure(throwable);
                                                            }
                                                        }
                                                );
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

            proximityBeaconProvider.getForObserved(getForObservedRequest)
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                    .subscribe(new Action1<GetForObservedResponse>() {
                        @Override
                        public void call(GetForObservedResponse getForObservedResponse) {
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
                        }
                    }, new Action1<Throwable>() {
                        @Override
                        public void call(Throwable throwable) {
                            Log.e("Exception while fetching attachments", throwable);
                            callback.onFailure(throwable);
                        }
                    });

        }
    }



    protected Observable<AttachmentInfo> createAttachment(final String googleAccountToken,
                                                          final Beacon apiBeacon,
                                                          final String namespace,
                                                          final String type,
                                                          final BeaconAttachment beaconAttachment) {

        Log.d("Creating beacon attachment '" + beaconAttachment + "'.");

        // The API isn't CRUD for attachments.  There is no way to update an attachment.  You can only create, delete, list.
        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
        return proximityBeaconProvider.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken)
                .flatMap(new Func1<BatchDeleteResponse, Observable<AttachmentInfo>>() {
                    @Override
                    public Observable<AttachmentInfo> call(BatchDeleteResponse batchDeleteResponse) {

                        final AttachmentInfo attachment = new AttachmentInfo();
                        try {
                            attachment.namespacedType = String.format("%s/%s", namespace, type);
                            byte[] beaconAttachmentBytes = beaconAttachment.convertToBytes();
                            attachment.data = Base64.encodeToString(beaconAttachmentBytes, Base64.NO_WRAP);
                        } catch (IOException e) {
                            Log.e("Unable to serialize BeaconAttachment.", e);
                            return Observable.error(e);
                        }

                        return proximityBeaconProvider.createAttachment(attachment, apiBeacon.getBeaconName(), googleAccountToken);
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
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
