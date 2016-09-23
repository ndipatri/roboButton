package com.ndipatri.iot.roboButton.providers.eddystone.google;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.support.annotation.Nullable;
import android.util.Base64;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.ndipatri.iot.roboButton.R;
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

    private Context context;

    private BeaconDao beaconDao;

    protected final ProximityBeaconProvider proximityBeaconProvider;

    protected AttachmentCache attachmentCache = new AttachmentCache(5 * 60 * 1000);

    public ProximityBeaconHelper(final ProximityBeaconProvider proximityBeaconProvider,
                                 final BusProvider bus,
                                 final ButtonDao buttonDao,
                                 final BeaconDao beaconDao,
                                 final Context context) {
        this.proximityBeaconProvider = proximityBeaconProvider;
        this.bus = bus;
        this.buttonDao = buttonDao;
        this.beaconDao = beaconDao;
        this.context = context;

        namespaceObservable = getOAuthToken()
                .flatMap(googleAccountToken -> proximityBeaconProvider.listNamespaces(googleAccountToken))
                .flatMap(listNamespacesResponse -> {
                    String namespaceValue = (listNamespacesResponse.namespaces).get(0).namespaceName;
                    if (namespaceValue.startsWith("namespaces/")) {
                        namespaceValue = namespaceValue.substring("namespaces/".length());
                    }

                    return Observable.just(namespaceValue);

                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .cache();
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

    protected Observable<Beacon> activateBeacon(final Beacon apiBeacon) {

        // Within this method method, we reuse this Observable without reacquiring new token...
        final Observable<String> authTokenObservable = getOAuthToken().cache();

        return authTokenObservable
                .flatMap(googleAccountToken -> proximityBeaconProvider.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken))
                .flatMap(aVoid -> authTokenObservable)
                .flatMap(googleAccountToken -> proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    // NJD TODO - might be possible to always jsut try and register then authenticate.. even if already registered..
    // need ot see what happens when we attempt to register a registered beacon.. if it returns the beacon anyway, we can
    // do this and remove 'activateBeacon' method altogether and bring it into this method.
    protected Observable<Beacon> registerAndActivateBeacon(final Beacon apiBeacon) {

        return getOAuthToken()
                .flatMap(googleAccountToken -> proximityBeaconProvider.registerBeacon(apiBeacon, googleAccountToken))
                .flatMap(beacon -> activateBeacon(apiBeacon))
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
                .flatMap(googleAccountToken -> proximityBeaconProvider.getBeacon(apiBeacon.getBeaconName(), googleAccountToken))

                // Evaluate state of beacon and provision if necessary ...
                .flatMap(retrievedBeacon -> {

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
                    .flatMap(getForObservedResponse -> {

                        if (getForObservedResponse.beacons != null &&
                            getForObservedResponse.beacons.size() > 0 &&
                            null != getForObservedResponse.beacons.get(0).attachments) {

                            String data = getForObservedResponse.beacons.get(0).attachments.get(0).data;

                            byte[] attachmentBytes = Base64.decode(data, Base64.DEFAULT);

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
                                        .flatMap(googleAccountToken -> proximityBeaconProvider.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken)
                                        .flatMap((Func1<BatchDeleteResponse, Observable<BeaconAttachment>>) batchDeleteResponse -> {

                                            Log.e("ProximityAPI: Cleared out bad attachment.");
                                            return Observable.just(null);
                                        }));
                            } else {
                                Log.e("ProximityAPI: Retrieved attachment.");
                                attachmentCache.cacheAttachment(apiBeacon, attachment);
                                return Observable.just(attachment);
                            }
                        } else {
                            Log.e("ProximityAPI: Empty attachment.");

                            BeaconAttachment newAttachment = new BeaconAttachment();
                            newAttachment.setBeaconDescription(context.getString(R.string.a_new_beacon));
                            newAttachment.setBeaconRange(100);

                            attachmentCache.cacheAttachment(apiBeacon, newAttachment);

                            return Observable.just(newAttachment);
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
                .flatMap(googleAccountToken -> {

                    // The API isn't CRUD for attachments.  There is no way to update an attachment.  You can only create, delete, list.
                    // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
                    return proximityBeaconProvider.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken);
                })
                .flatMap(batchDeleteResponse -> authTokenObservable)
                .flatMap(googleAccountToken -> {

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

        Observable<BeaconAttachment> attachmentObservable =
                initializeProximityAPIForBeacon(apiBeacon)
                        .flatMap(beacon -> retrieveAttachment(eddystoneBeacon))
                        .cache();

        attachmentObservable.subscribe(beaconAttachment -> {
            Log.d("Attachment to update: '" + beaconAttachment + ".");
        }, throwable -> {
            Log.e("Error while retrieving attachment to update.", throwable);
        });

        namespaceObservable.subscribe(namespace -> {
            Log.d("Using namespace: '" + namespace + ".");
        }, throwable -> {
            Log.e("Error while retrieving namespace.", throwable);
        });

        return Observable.zip(attachmentObservable,
                              namespaceObservable,

                (attachment, namespace) -> {

                    if (null == attachment) {
                        attachment = new BeaconAttachment();
                    }

                    attachment.setBeaconDescription(description);

                    final BeaconAttachment attachmentToUpdate = attachment;

                    return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                        .flatMap(attachmentInfo -> {

                            int createdAttachmentBytes = attachmentInfo.data.length();
                            Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                            return Observable.just(attachmentToUpdate);
                        });
                })
        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(attachmentObservable1 -> attachmentObservable1)
        .doOnNext(updatedBeaconAttachment -> {

            // We're going to make the assumption that since we got a
            // success back, we do NOT need to retrieve this data from
            // the very same Proximity API.. We'll assume the data exists.
            eddystoneBeacon.setDescription(description);
            beaconDao.putNearbyBeacon(eddystoneBeacon);
            attachmentCache.cacheAttachment(apiBeacon, updatedBeaconAttachment);

            bus.post(new BeaconFoundEvent(eddystoneBeacon));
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
                .flatMap(beacon -> retrieveAttachment(eddystoneBeacon));

        return Observable.zip(attachmentObservable,
                              namespaceObservable,

                (attachment, namespace) -> {

                    if (null == attachment) {
                        attachment = new BeaconAttachment();
                    }

                    attachment.setBeaconRange(range);

                    final BeaconAttachment attachmentToUpdate = attachment;

                    return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                        .flatMap(attachmentInfo -> {

                            int createdAttachmentBytes = attachmentInfo.data.length();
                            Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                            return Observable.just(attachmentToUpdate);
                        });
                })

        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(attachmentObservable1 -> attachmentObservable1)
        .doOnNext(updatedBeaconAttachment -> {

            // We're going to make the assumption that since we got a
            // success back, we do NOT need to retrieve this data from
            // the very same Proximity API.. We'll assume the data exists.
            eddystoneBeacon.setDistanceThreshold(range);
            beaconDao.putNearbyBeacon(eddystoneBeacon);
            attachmentCache.cacheAttachment(apiBeacon, updatedBeaconAttachment);

            bus.post(new BeaconFoundEvent(eddystoneBeacon));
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
                .flatMap(beacon -> retrieveAttachment(eddystoneBeacon));

        return Observable.zip(attachmentObservable,
                              namespaceObservable,

                (attachment, namespace) -> {

                    if (null == attachment) {
                        attachment = new BeaconAttachment();
                        attachment.setBeaconDescription("");
                    }

                    attachment.setButtonDescription(button.getId(), description);

                    final BeaconAttachment attachmentToUpdate = attachment;

                    return createAttachment(apiBeacon, namespace, "string", attachmentToUpdate)
                        .flatMap(attachmentInfo -> {

                            int createdAttachmentBytes = attachmentInfo.data.length();
                            Log.d("ProximityAPI: Assigned attachment with value length '" + createdAttachmentBytes + "'.");

                            return Observable.just(attachmentToUpdate);
                        });
                })

        // zip() wraps result in Observable, so we have a double-Observable we have to flatten.. wtf
        .flatMap(attachmentObservable1 -> attachmentObservable1)
        .doOnNext(updatedBeaconAttachment -> {

            // We update this now and save new value to our persistence layer.  Presumably, this persistence
            // layer will be loaded with this cloud data upon initial button discovery elsewhere.
            button.setName(description);
            buttonDao.createOrUpdateButton(button);

            postButtonUpdatedEvent(button.getId());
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
