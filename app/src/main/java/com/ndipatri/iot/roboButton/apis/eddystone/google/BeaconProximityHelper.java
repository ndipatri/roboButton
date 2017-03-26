package com.ndipatri.iot.roboButton.apis.eddystone.google;

import android.content.Context;
import android.content.Intent;
import android.util.Base64;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.common.base.Optional;
import com.google.common.collect.ImmutableList;
import com.jakewharton.retrofit2.adapter.rxjava2.HttpException;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.AuthenticationActivity;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.AttachmentInfo;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.GetForObservedRequest;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.joda.time.DateTime;

import java.io.IOException;
import java.io.InvalidClassException;
import java.security.InvalidParameterException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import io.reactivex.Completable;
import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;
import io.realm.Realm;

/**
 * This provides convenience methods for using Google's Proximity API.  This class handles
 * simple failure feedback with UI (currently Toasts).
 */
public class BeaconProximityHelper {

    private static final int PROXIMITY_API_CALL_TIMEOUT_MILLIS = 5000;

    private static RoboLogger Log = new RoboLogger(BeaconProximityHelper.class);

    private static final String OAUTH_SCOPE_PROXIMITY =
            "oauth2:https://www.googleapis.com/auth/userlocation.beacon.registry";

    private Observable<String> namespaceObservable;

    private Context context;

    private BeaconDao beaconDao;

    private final BeaconProximityAPI beaconProximityAPI;

    private AttachmentCache attachmentCache = new AttachmentCache();

    public BeaconProximityHelper(final BeaconProximityAPI beaconProximityAPI,
                                 final BeaconDao beaconDao,
                                 final Context context) {
        this.beaconProximityAPI = beaconProximityAPI;
        this.beaconDao = beaconDao;
        this.context = context;

        namespaceObservable = getOAuthToken()
                .flatMap(googleAccountToken -> beaconProximityAPI.listNamespaces(googleAccountToken))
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
     * <p>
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

    /**
     * This assumes the google account has already been selected.
     */
    public Observable<String> getOAuthToken() {
        return getOAuthToken(null);
    }

    public Observable<String> getOAuthToken(final String _selectedGoogleAccount) {
        return Observable.create((ObservableEmitter<String> subscriber) -> {

            String selectedGoogleAccount = _selectedGoogleAccount;
            if (null == selectedGoogleAccount) {
                selectedGoogleAccount = RBApplication.getInstance().getGoogleAccountForOAuth().get();
            }

            String oauthToken = null;
            try {
                Log.d("Retrieving Google OAuth token for Account '" + selectedGoogleAccount + "'...");
                // This is usually not a network call, but sometimes it can be...
                oauthToken = GoogleAuthUtil.getToken(RBApplication.getInstance().getApplicationContext(),
                        selectedGoogleAccount,
                        OAUTH_SCOPE_PROXIMITY);

                if (null == oauthToken) {
                    Log.e("Retrieved null OAuth token.");
                    subscriber.onError(new InvalidParameterException());
                } else {
                    Log.e("Retrieved OAuth token '" + oauthToken + "'.");
                    subscriber.onNext(oauthToken);
                }
            } catch (Exception ex) {
                Log.e("Exception retrieving OAuth token.", ex);

                subscriber.onError(ex);
            }

            subscriber.onComplete();
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<Beacon> activateBeacon(final Beacon apiBeacon) {

        return getOAuthToken()
                .flatMap(googleAccountToken -> beaconProximityAPI.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken))
                .flatMap(aVoid -> getOAuthToken())
                .flatMap(googleAccountToken -> beaconProximityAPI.getBeacon(apiBeacon.getBeaconName(), googleAccountToken))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    // NJD TODO - might be possible to always jsut try and register then authenticate.. even if already registered..
    // need ot see what happens when we attempt to register a registered beacon.. if it returns the beacon anyway, we can
    // do this and remove 'activateBeacon' method altogether and bring it into this method.
    private Observable<Beacon> registerAndActivateBeacon(final Beacon apiBeacon) {

        Log.d("New beacon found.  Registering and activating...");

        return getOAuthToken()
                .flatMap(googleAccountToken -> beaconProximityAPI.registerBeacon(apiBeacon, googleAccountToken))
                .flatMap(beacon -> activateBeacon(apiBeacon))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    /**
     * We lazy-initialize and register any beacons we encounter.  They do not need provisioning
     * ahead of time.
     * <p>
     * Requires user google account to be authorized. We assume this has already been
     * done.
     *
     * @param apiBeacon
     */
    private Observable<Beacon> initializeProximityAPIForBeacon(final Beacon apiBeacon) {

        return getOAuthToken()

                // Retrieve beacon using oauth token ..
                .flatMap(googleAccountToken -> beaconProximityAPI.getBeacon(apiBeacon.getBeaconName(), googleAccountToken))

                .onErrorResumeNext(throwable -> {
                    if (((HttpException) throwable).code() == 404) {
                        return registerAndActivateBeacon(apiBeacon);
                    } else {
                        return Observable.error(throwable);
                    }
                })

                // Evaluate state of beacon and provision if necessary ...
                .flatMap(retrievedBeacon -> {

                    if (retrievedBeacon.status.equals(Beacon.STATUS_INACTIVE)) {

                        return activateBeacon(apiBeacon);

                    } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                            // at one point, the Proximity API would return a Beacon object
                            // with NOT_FOUND status, but eventually the API began returning
                            // 404 HTTP response.. I keep this here just in case.
                            retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                        return registerAndActivateBeacon(apiBeacon);
                    } else if (retrievedBeacon.status.equals(Beacon.STATUS_ACTIVE)) {

                        // beacon already provisioned.. just return
                        return Observable.just(apiBeacon);
                    } else {
                        return Observable.empty();
                    }
                })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    /**
     * This does not require the user to authorize with their google account.  Any user can retrieve
     * attachment information.
     * <p>
     * A timed-cache is used here so multiple calls can be made in a short period of time.
     *
     * @param eddystoneBeacon
     */
    public Observable<BeaconAttachment> retrieveAttachment(final EddystoneBeacon eddystoneBeacon) {

        final Beacon apiBeacon = new Beacon(eddystoneBeacon);

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {

            Log.d("Using cached attachment data.");
            return Observable.just(cachedAttachment.get());

        } else {

            final GetForObservedRequest getForObservedRequest = new GetForObservedRequest();
            getForObservedRequest.namespacedTypes = ImmutableList.of("*");
            getForObservedRequest.observations = ImmutableList.of(new GetForObservedRequest.Observation(apiBeacon.advertisedId));

            return beaconProximityAPI.getForObserved(getForObservedRequest)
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
                                        .flatMap(googleAccountToken -> beaconProximityAPI.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken)
                                        .flatMap((batchDeleteResponse -> {
                                            Log.e("ProximityAPI: Cleared out bad attachment.");
                                            return Observable.empty();
                                        })));
                            } else {
                                Log.e("ProximityAPI: Retrieved attachment.");
                                attachmentCache.cacheAttachment(apiBeacon, attachment);

                                return Observable.just(attachment);
                            }
                        } else {
                            Log.e("ProximityAPI: Empty attachment.");

                            BeaconAttachment newAttachment = new BeaconAttachment();
                            newAttachment.setBeaconDescription(context.getString(R.string.a_new_beacon));
                            newAttachment.setBeaconRange(EddystoneBeacon.BEACON_MAX_RANGE_DEFAULT);

                            attachmentCache.cacheAttachment(apiBeacon, newAttachment);

                            return Observable.just(newAttachment);
                        }
                    })

                    // NJD TODO
                    //.timeout(PROXIMITY_API_CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS,
                             //Observable.create(subscriber -> subscriber.onError(new TimeoutException())))

                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread());
        }
    }

    private Observable<AttachmentInfo> renderAttachmentInfo(EddystoneBeacon updatedBeacon) {

        return namespaceObservable
                .flatMap(namespace -> Observable.create((ObservableEmitter<AttachmentInfo> subscriber) -> {

                    BeaconAttachment beaconAttachment = new BeaconAttachment();

                    beaconAttachment.setBeaconDescription(updatedBeacon.getDescription());
                    beaconAttachment.setBeaconRange(updatedBeacon.getDistanceThreshold());

                    final AttachmentInfo attachment = new AttachmentInfo();
                    try {
                        attachment.namespacedType = String.format("%s/%s", namespace, "string");
                        byte[] beaconAttachmentBytes = beaconAttachment.convertToBytes();
                        attachment.data = Base64.encodeToString(beaconAttachmentBytes, Base64.NO_WRAP);
                    } catch (IOException e) {
                        Log.e("Unable to serialize BeaconAttachment.", e);
                        subscriber.onError(e);
                    }

                    Log.d("Rendered beacon attachment '" + beaconAttachment + "'.");

                    subscriber.onNext(attachment);
                    subscriber.onComplete();
                }))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    // Please be sure the passed Beacon is a DTO (detached) not DAO (attached to Realm)
    public Completable updateBeacon(final EddystoneBeacon updatedBeacon) {

        final Beacon apiBeacon = new Beacon(updatedBeacon);

        // The API isn't CRUD for attachments.  There is no way to createOrUpdate an attachment.  You can only create, delete, list.
        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
        return initializeProximityAPIForBeacon(apiBeacon)
                .flatMap(beacon -> getOAuthToken())
                .flatMap(googleAccountToken -> beaconProximityAPI.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken))
                .flatMap(batchDeleteResponse -> getOAuthToken())
                .zipWith(renderAttachmentInfo(updatedBeacon), (googleAccountToken, attachmentInfo) -> {
                    return beaconProximityAPI.createAttachment(attachmentInfo, apiBeacon.getBeaconName(), googleAccountToken);
                })
                .flatMap(attachmentInfoObservable -> attachmentInfoObservable)
                .flatMapCompletable(attachmentInfo -> subscriber -> {
                    Log.d("Updated Beacon '" + updatedBeacon + "'");

                    Realm realm = Realm.getDefaultInstance();

                    try {
                        // We need to get beacon DAO on this thread...
                        Optional<EddystoneBeacon> oldEddystoneBeaconOptional = beaconDao.getBeaconById(realm, updatedBeacon.getHardwareAddress());
                        if (oldEddystoneBeaconOptional.isPresent()) {
                            realm.executeTransaction(realm1 -> realm1.copyToRealmOrUpdate(oldEddystoneBeaconOptional.get()));

                            BeaconAttachment beaconAttachment = new BeaconAttachment();

                            beaconAttachment.setBeaconDescription(updatedBeacon.getDescription());
                            beaconAttachment.setBeaconRange(updatedBeacon.getDistanceThreshold());

                            attachmentCache.cacheAttachment(apiBeacon, beaconAttachment);

                            subscriber.onComplete();
                        }
                    } finally {
                        realm.close();
                    }
                })

                // NJD TODO
                //.timeout(PROXIMITY_API_CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)

                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    private class AttachmentCache {

        // Every 30 minutes to save on API calls... The only way this is a problem is if
        // you have two devices changing the same beacon attachment info.
        protected long attachmentLifeMillis = 30 * 60 * 1000;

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
