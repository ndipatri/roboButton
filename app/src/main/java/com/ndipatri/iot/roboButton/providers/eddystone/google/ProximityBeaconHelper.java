package com.ndipatri.iot.roboButton.providers.eddystone.google;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.support.annotation.Nullable;
import android.util.Base64;

import com.google.android.gms.auth.GoogleAuthUtil;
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
import java.security.InvalidParameterException;
import java.util.HashMap;
import java.util.Map;

import rx.Observable;
import rx.Subscriber;
import rx.android.schedulers.AndroidSchedulers;
import rx.functions.Action1;
import rx.functions.Func1;
import rx.functions.Func2;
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

                String selectedGoogleAccount = RBApplication.getInstance().getGoogleAccountForOAuth();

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
                    })
                    .cache() // we only need to get namespace once.
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread());
        }

        return namespaceObservable;
    }

    protected Observable<Beacon> activateBeacon(final Beacon apiBeacon) {

        // Within this method method, we reuse this Observable without reacquiring new token...
        final Observable<String> authTokenObservable = getOAuthToken().cache();

        return authTokenObservable
                .flatMap(new Func1<String, Observable<Void>>() {
                    @Override
                    public Observable<Void> call(final String googleAccountToken) {
                        return proximityBeaconProvider.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken);
                    }
                })
                .flatMap(new Func1<Void, Observable<String>>() {
                    @Override
                    public Observable<String> call(Void aVoid) {
                        return authTokenObservable;
                    }
                })
                .flatMap(new Func1<String, Observable<Beacon>>() {
                    @Override
                    public Observable<Beacon> call(String googleAccountToken) {
                        return proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken);
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    // NJD TODO - might be possible to always jsut try and register then authenticate.. even if already registered..
    // need ot see what happens when we attempt to register a registered beacon.. if it returns the beacon anyway, we can
    // do this and remove 'activateBeacon' method altogether and bring it into this method.
    protected Observable<Beacon> registerAndActivateBeacon(final Beacon apiBeacon) {

        return getOAuthToken()
                .flatMap(new Func1<String, Observable<Beacon>>() {
                    @Override
                    public Observable<Beacon> call(String googleAccountToken) {
                        return proximityBeaconProvider.registerBeacon(apiBeacon, googleAccountToken);
                    }
                })
                .flatMap(new Func1<Beacon, Observable<Beacon>>() {
                    @Override
                    public Observable<Beacon> call(Beacon beacon) {
                        return activateBeacon(apiBeacon);
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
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

        // Within this method method, we reuse this Observable without reacquiring new token...
        final Observable<String> authTokenObservable = getOAuthToken().cache();

        return authTokenObservable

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

                                return activateBeacon(apiBeacon);

                            } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                                       retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                                return registerAndActivateBeacon(apiBeacon);
                            } else if (retrievedBeacon.status.equals(Beacon.STATUS_ACTIVE)) {

                                // beacon already provisioned.. just return
                                return Observable.just(apiBeacon);
                            } else {
                                return Observable.error(null);
                            }
                        }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }


    /**
     * This does not require the user to authorize with their google account.  Any user can retrieve
     * attachment information.
     *
     * A timed-cache is used here so multiple calls can be made in a short period of time.
     *
     * @param eddystoneBeacon
     */
    public Observable<BeaconAttachment> retrieveAttachment(final EddystoneBeacon eddystoneBeacon) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {

            return Observable.just(cachedAttachment.get());

        } else {

            final GetForObservedRequest getForObservedRequest = new GetForObservedRequest();
            getForObservedRequest.namespacedTypes = ImmutableList.of("*");
            getForObservedRequest.observations = ImmutableList.of(new GetForObservedRequest.Observation(apiBeacon.advertisedId));

            return proximityBeaconProvider.getForObserved(getForObservedRequest)
                    .flatMap(new Func1<GetForObservedResponse, Observable<BeaconAttachment>>() {
                        @Override
                        public Observable<BeaconAttachment> call(GetForObservedResponse getForObservedResponse) {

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

                                    return Observable.error(e);
                                }

                                if (corruptAttachment) {

                                    // just delete attachment and return null
                                    return getOAuthToken()
                                            .flatMap(new Func1<String, Observable<BeaconAttachment>>() {
                                                @Override
                                                public Observable<BeaconAttachment> call(String googleAccountToken) {
                                                    return proximityBeaconProvider.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken)
                                                            .flatMap(new Func1<BatchDeleteResponse, Observable<BeaconAttachment>>() {
                                                                @Override
                                                                public Observable<BeaconAttachment> call(BatchDeleteResponse batchDeleteResponse) {

                                                                    Log.e("ProximityAPI: Cleared out bad attachment.");
                                                                    return Observable.just(null);
                                                                }
                                                            });
                                                }
                                            });
                                } else {
                                    Log.e("ProximityAPI: Retrieved attachment.");
                                    attachmentCache.cacheAttachment(apiBeacon, attachment);

                                    return Observable.just(attachment);
                                }
                            } else {
                                Log.e("ProximityAPI: Empty attachment.");
                                return Observable.just(null);
                            }
                        }
                    })
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread());
        }
    }

    protected Observable<AttachmentInfo> createAttachment(final Beacon apiBeacon,
                                                          final String namespace,
                                                          final String type,
                                                          final BeaconAttachment beaconAttachment) {

        Log.d("Creating beacon attachment '" + beaconAttachment + "'.");

        // Within this method method, we reuse this Observable without reacquiring new token...
        final Observable<String> authTokenObservable = getOAuthToken().cache();

        return authTokenObservable
                .flatMap(new Func1<String, Observable<BatchDeleteResponse>>() {
                    @Override
                    public Observable<BatchDeleteResponse> call(final String googleAccountToken) {

                        // The API isn't CRUD for attachments.  There is no way to update an attachment.  You can only create, delete, list.
                        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
                        return proximityBeaconProvider.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken);
                    }
                })
                .flatMap(new Func1<BatchDeleteResponse, Observable<String>>() {
                    @Override
                    public Observable<String> call(BatchDeleteResponse batchDeleteResponse) {
                        return authTokenObservable;
                    }
                })
                .flatMap(new Func1<String, Observable<AttachmentInfo>>() {
                    @Override
                    public Observable<AttachmentInfo> call(String googleAccountToken) {

                        // NJD TODO - Not sure how to evaluate BatchDeleteResponse? Assume if here,
                        // there were no errors so we proceed...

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

    /**
     * This updates this beacon's description in the Google Cloud (using Proximity API)
     *
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param description
     */
    public Observable<BeaconAttachment> updateBeaconDescription(final EddystoneBeacon eddystoneBeacon,
                                                                final String description) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Observable<BeaconAttachment> attachmentObservable = initializeProximityAPIForBeacon(apiBeacon)
            .flatMap(new Func1<Beacon, Observable<BeaconAttachment>>() {
                @Override
                public Observable<BeaconAttachment> call(Beacon beacon) {
                    return retrieveAttachment(eddystoneBeacon);
                }
            });

        Observable<String> namespaceObservable = getNamespace();

        return Observable.zip(attachmentObservable, namespaceObservable, new Func2<BeaconAttachment, String, Observable<BeaconAttachment>>() {
                    @Override
                    public Observable<BeaconAttachment> call(BeaconAttachment attachment, final String namespace) {

                        if (null == attachment) {
                            attachment = new BeaconAttachment();
                        }

                        attachment.setBeaconDescription(description);

                        final BeaconAttachment attachmentToUpdate = attachment;

                        return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                                .flatMap(new Func1<AttachmentInfo, Observable<BeaconAttachment>>() {
                                    @Override
                                    public Observable<BeaconAttachment> call(AttachmentInfo attachmentInfo) {

                                        int createdAttachmentBytes = attachmentInfo.data.length();
                                        Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                                        return Observable.just(attachmentToUpdate);
                                    }
                                });
                    }
        })
        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(new Func1<Observable<BeaconAttachment>, Observable<BeaconAttachment>>() {
            @Override
            public Observable<BeaconAttachment> call(Observable<BeaconAttachment> attachmentObservable) {
                return attachmentObservable;
            }
        })
        .doOnNext(new Action1<BeaconAttachment>() {
            @Override
            public void call(BeaconAttachment updatedBeaconAttachment) {

                // We're going to make the assumption that since we got a
                // success back, we do NOT need to retrieve this data from
                // the very same Proximity API.. We'll assume the data exists.
                eddystoneBeacon.setDescription(description);
                beaconDao.putNearbyBeacon(eddystoneBeacon);
                attachmentCache.cacheAttachment(apiBeacon, updatedBeaconAttachment);

                bus.post(new BeaconFoundEvent(eddystoneBeacon));
            }
        })
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    /**
     * This updates this beacon's range in the Google Cloud (using Proximity API)
     * <p>
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param range
     */
    public Observable<BeaconAttachment> updateBeaconRange(final EddystoneBeacon eddystoneBeacon,
                                                          final int range) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Observable<BeaconAttachment> attachmentObservable = initializeProximityAPIForBeacon(apiBeacon)
                .flatMap(new Func1<Beacon, Observable<BeaconAttachment>>() {
                    @Override
                    public Observable<BeaconAttachment> call(Beacon beacon) {
                        return retrieveAttachment(eddystoneBeacon);
                    }
                });

        Observable<String> namespaceObservable = getNamespace();

        return Observable.zip(attachmentObservable, namespaceObservable, new Func2<BeaconAttachment, String, Observable<BeaconAttachment>>() {
            @Override
            public Observable<BeaconAttachment> call(BeaconAttachment attachment, final String namespace) {

                if (null == attachment) {
                    attachment = new BeaconAttachment();
                }

                attachment.setBeaconRange(range);

                final BeaconAttachment attachmentToUpdate = attachment;

                return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                        .flatMap(new Func1<AttachmentInfo, Observable<BeaconAttachment>>() {
                            @Override
                            public Observable<BeaconAttachment> call(AttachmentInfo attachmentInfo) {

                                int createdAttachmentBytes = attachmentInfo.data.length();
                                Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                                return Observable.just(attachmentToUpdate);
                            }
                        });
            }
        })
        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(new Func1<Observable<BeaconAttachment>, Observable<BeaconAttachment>>() {
            @Override
            public Observable<BeaconAttachment> call(Observable<BeaconAttachment> attachmentObservable) {
                return attachmentObservable;
            }
        })
        .doOnNext(new Action1<BeaconAttachment>() {
            @Override
            public void call(BeaconAttachment updatedBeaconAttachment) {

                // We're going to make the assumption that since we got a
                // success back, we do NOT need to retrieve this data from
                // the very same Proximity API.. We'll assume the data exists.
                eddystoneBeacon.setDistanceThreshold(range);
                beaconDao.putNearbyBeacon(eddystoneBeacon);
                attachmentCache.cacheAttachment(apiBeacon, updatedBeaconAttachment);

                bus.post(new BeaconFoundEvent(eddystoneBeacon));
            }
        })
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    /**
     * This updates this button's description in the Google Cloud (using Proximity API)
     * <p>
     * This information is associated with the given beacon.
     * <p>
     * Requires user google account to be authorized.
     *
     * @param eddystoneBeacon
     * @param button
     * @param description
     */
    public Observable<BeaconAttachment> updateButtonDescription(final EddystoneBeacon eddystoneBeacon,
                                                                final Button button,
                                                                final String description) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Observable<BeaconAttachment> attachmentObservable = initializeProximityAPIForBeacon(apiBeacon)
                .flatMap(new Func1<Beacon, Observable<BeaconAttachment>>() {
                    @Override
                    public Observable<BeaconAttachment> call(Beacon beacon) {
                        return retrieveAttachment(eddystoneBeacon);
                    }
                });

        Observable<String> namespaceObservable = getNamespace();

        return Observable.zip(attachmentObservable, namespaceObservable, new Func2<BeaconAttachment, String, Observable<BeaconAttachment>>() {
            @Override
            public Observable<BeaconAttachment> call(BeaconAttachment attachment, final String namespace) {

                if (null == attachment) {
                    attachment = new BeaconAttachment();
                    attachment.setBeaconDescription("");
                }

                attachment.setButtonDescription(button.getId(), description);

                final BeaconAttachment attachmentToUpdate = attachment;

                return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                        .flatMap(new Func1<AttachmentInfo, Observable<BeaconAttachment>>() {
                            @Override
                            public Observable<BeaconAttachment> call(AttachmentInfo attachmentInfo) {

                                int createdAttachmentBytes = attachmentInfo.data.length();
                                Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                                return Observable.just(attachmentToUpdate);
                            }
                        });
            }
        })
        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(new Func1<Observable<BeaconAttachment>, Observable<BeaconAttachment>>() {
            @Override
            public Observable<BeaconAttachment> call(Observable<BeaconAttachment> attachmentObservable) {
                return attachmentObservable;
            }
        })
        .doOnNext(new Action1<BeaconAttachment>() {
            @Override
            public void call(BeaconAttachment updatedBeaconAttachment) {

                // We update this now and save new value to our persistence layer.  Presumably, this persistence
                // layer will be loaded with this cloud data upon initial button discovery elsewhere.
                button.setName(description);
                buttonDao.createOrUpdateButton(button);

                postButtonUpdatedEvent(button.getId());
            }
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    protected void postButtonUpdatedEvent(final String buttonId) {
        new Handler(RBApplication.getInstance().getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new ButtonUpdatedEvent(buttonId));
            }
        });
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
