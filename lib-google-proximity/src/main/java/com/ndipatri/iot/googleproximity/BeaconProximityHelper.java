package com.ndipatri.iot.googleproximity;

import android.content.Context;
import android.content.Intent;
import android.util.Base64;
import android.util.Log;

import com.google.android.gms.auth.GoogleAuthUtil;
import com.google.common.base.Optional;
import com.jakewharton.retrofit2.adapter.rxjava2.HttpException;
import com.ndipatri.iot.googleproximity.activities.AuthenticationActivity;
import com.ndipatri.iot.googleproximity.container.GoogleProximity;
import com.ndipatri.iot.googleproximity.models.BeaconAttachment;
import com.ndipatri.iot.googleproximity.models.EddystoneBeacon;
import com.ndipatri.iot.googleproximity.models.api.AttachmentInfo;
import com.ndipatri.iot.googleproximity.models.api.Beacon;

import org.joda.time.DateTime;

import java.io.IOException;
import java.security.InvalidParameterException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import io.reactivex.Completable;
import io.reactivex.Single;
import io.reactivex.SingleEmitter;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.schedulers.Schedulers;

public class BeaconProximityHelper {

    private static final String TAG = BeaconProximityHelper.class.getSimpleName();

    private static final int PROXIMITY_API_CALL_TIMEOUT_MILLIS = 10000;

    private static final String OAUTH_SCOPE_PROXIMITY =
            "oauth2:https://www.googleapis.com/auth/userlocation.beacon.registry";

    private Single<String> namespaceSingle;

    private Context context;

    private final BeaconProximityAPI beaconProximityAPI;

    private AttachmentCache attachmentCache = new AttachmentCache();

    public BeaconProximityHelper(final BeaconProximityAPI beaconProximityAPI,
                                 final Context context) {
        this.beaconProximityAPI = beaconProximityAPI;
        this.context = context;

        namespaceSingle = getOAuthToken()
                .flatMap(googleAccountToken -> beaconProximityAPI.getNamespace(googleAccountToken))
                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread())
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
        if (!GoogleProximity.getInstance().hasGoogleAccountForOAuth()) {
            Intent intent = new Intent(context, AuthenticationActivity.class);
            activity.startActivity(intent);

            /**
            Intent intent = new Intent(android.content.Intent.ACTION_VIEW);
            ComponentName cName = new ComponentName("com.ndipatri.iot.googleproximity", "com.ndipatri.iot.googleproximity.activities.AuthenticationActivity");
            intent.setComponent(;
            startActivity(intent);
             **/
        }
    }

    /**
     * This does not require the user to authorize with their google account.  Any user can retrieve
     * attachment information.
     * <p>
     * A timed-cache is used here so multiple calls can be made in a short period of time.
     *
     * @param advertiseId
     */
    public Single<Optional<BeaconAttachment>> retrieveAttachment(final byte[] advertiseId) {

        final Beacon apiBeacon = new Beacon(advertiseId);

        Optional<BeaconAttachment> cachedAttachment = attachmentCache.getAttachment(apiBeacon);

        if (cachedAttachment.isPresent()) {

            Log.d(TAG, "Using cached attachment data.");
            return Single.just(cachedAttachment);

        } else {

            return beaconProximityAPI.getBeaconAttachment(apiBeacon.advertisedId)
                    .flatMap(beaconAttachment -> Single.create((SingleEmitter<Optional<BeaconAttachment>> subscriber) -> {

                        BeaconAttachment renderedAttachment = null;

                        if (null != beaconAttachment) {
                            Log.e(TAG, "ProximityAPI: Retrieved attachment.");
                            renderedAttachment = beaconAttachment;
                        } else {
                            Log.e(TAG, "ProximityAPI: Empty attachment.");

                            renderedAttachment = new BeaconAttachment();
                            renderedAttachment.setBeaconDescription(EddystoneBeacon.BEACON_NAME_DEFAULT);
                            renderedAttachment.setBeaconRange(EddystoneBeacon.BEACON_MAX_RANGE_DEFAULT);
                            renderedAttachment.setPlaceId(null);
                        }

                        attachmentCache.cacheAttachment(apiBeacon, beaconAttachment);
                        subscriber.onSuccess(Optional.of(beaconAttachment));
                    }))

                    .onErrorResumeNext(throwable -> {
                        if (throwable instanceof BeaconProximityAPI.CorruptAttachmentException) {
                            // We would like to remove corrupt attachment here, but we cannot as
                            // we don't want to assume user needs these permissions.. we are only
                            // try to read attachment here..  so we simply assume no attachment.
                        }

                        return Single.just(Optional.absent());
                    })

                    .timeout(PROXIMITY_API_CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)

                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread());
        }
    }

    // Please be sure the passed Beacon is a DTO (detached) not DAO (attached to Realm)
    public Completable updateBeacon(final byte[] advertiseId,
                                    final String description,
                                    final Integer distanceThreshold,
                                    final String placeId) {

        final Beacon apiBeacon = new Beacon(advertiseId);

        // The API isn't CRUD for attachments.  There is no way to createOrUpdate an attachment.  You can only create, delete, list.
        // So for now, we delete all existing and just add one.. so retrieval is therefore easy.
        return initializeProximityAPIForBeacon(apiBeacon)
                .andThen(getOAuthToken())
                .flatMap(googleAccountToken -> beaconProximityAPI.batchDeleteAttachments(apiBeacon.getBeaconName(), googleAccountToken))
                .flatMap(batchDeleteResponse -> getOAuthToken())
                .zipWith(renderAttachmentInfo(description, distanceThreshold, placeId),
                        (googleAccountToken, attachmentInfo) -> beaconProximityAPI.createAttachment(attachmentInfo, apiBeacon.getBeaconName(), googleAccountToken))
                .flatMap(attachmentInfoObservable -> attachmentInfoObservable)
                .flatMapCompletable(attachmentInfo -> subscriber -> {
                    Log.d(TAG, "Updated Beacon '" + advertiseId + "'");

                    BeaconAttachment beaconAttachment = new BeaconAttachment();

                    beaconAttachment.setBeaconDescription(description);
                    beaconAttachment.setBeaconRange(distanceThreshold);
                    beaconAttachment.setPlaceId(placeId);

                    attachmentCache.cacheAttachment(apiBeacon, beaconAttachment);

                    subscriber.onComplete();
                })

                .timeout(PROXIMITY_API_CALL_TIMEOUT_MILLIS, TimeUnit.MILLISECONDS)

                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }

    public Single<String> getOAuthToken(final String _selectedGoogleAccount) {
        return Single.create((SingleEmitter<String> subscriber) -> {

            String selectedGoogleAccount = _selectedGoogleAccount;
            if (null == selectedGoogleAccount) {
                selectedGoogleAccount = GoogleProximity.getInstance().getGoogleAccountForOAuth().get();
            }

            String oauthToken = null;
            try {
                Log.d(TAG, "Retrieving Google OAuth token for Account '" + selectedGoogleAccount + "'...");
                // This is usually not a network call, but sometimes it can be...
                oauthToken = GoogleAuthUtil.getToken(context,
                        selectedGoogleAccount,
                        OAUTH_SCOPE_PROXIMITY);

                if (null == oauthToken) {
                    Log.e(TAG, "Retrieved null OAuth token.");
                    subscriber.onError(new InvalidParameterException());
                } else {
                    Log.e(TAG, "Retrieved OAuth token '" + oauthToken + "'.");
                    subscriber.onSuccess(oauthToken);
                }
            } catch (Exception ex) {
                Log.e(TAG, "Exception retrieving OAuth token.", ex);

                subscriber.onError(ex);
            }
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    private Single<String> getOAuthToken() {
        return getOAuthToken(null);
    }

    private Completable registerAndActivateBeacon(final Beacon apiBeacon) {

        Log.d(TAG, "New beacon found.  Registering and activating...");

        return getOAuthToken()
                .flatMap(googleAccountToken -> beaconProximityAPI.registerBeacon(apiBeacon, googleAccountToken))
                .flatMap(beacon -> getOAuthToken())
                .flatMapCompletable(googleAccountToken -> beaconProximityAPI.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken))

                .subscribeOn(Schedulers.io()).observeOn(AndroidSchedulers.mainThread());
    }

    private Single<AttachmentInfo> renderAttachmentInfo(final String description,
                                                        final Integer distanceThreshold,
                                                        final String placeId) {

        return namespaceSingle
                .flatMap(namespace -> Single.create((SingleEmitter<AttachmentInfo> subscriber) -> {

                    BeaconAttachment beaconAttachment = new BeaconAttachment();

                    beaconAttachment.setBeaconDescription(description);
                    beaconAttachment.setBeaconRange(distanceThreshold);
                    beaconAttachment.setPlaceId(placeId);

                    final AttachmentInfo attachment = new AttachmentInfo();
                    try {
                        attachment.namespacedType = String.format("%s/%s", namespace, "string");
                        byte[] beaconAttachmentBytes = beaconAttachment.convertToBytes();
                        attachment.data = Base64.encodeToString(beaconAttachmentBytes, Base64.NO_WRAP);
                    } catch (IOException e) {
                        Log.e(TAG, "Unable to serialize BeaconAttachment.", e);
                        subscriber.onError(e);
                    }

                    Log.d(TAG, "Rendered beacon attachment '" + beaconAttachment + "'.");

                    subscriber.onSuccess(attachment);
                }))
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
    private Completable initializeProximityAPIForBeacon(final Beacon apiBeacon) {

        return getOAuthToken()

                .flatMap(googleAccountToken -> beaconProximityAPI.getBeacon(apiBeacon.getBeaconName(), googleAccountToken))

                // Evaluate state of beacon and provision if necessary ...
                .flatMapCompletable(retrievedBeacon -> {

                    if (retrievedBeacon.status.equals(Beacon.STATUS_INACTIVE)) {

                        return getOAuthToken()
                                .flatMapCompletable(googleAccountToken -> beaconProximityAPI.activateBeacon(apiBeacon.getBeaconName(), googleAccountToken));

                    } else if (retrievedBeacon.status.equals(Beacon.STATUS_UNREGISTERED) ||
                            // at one point, the Proximity API would return a Beacon object
                            // with NOT_FOUND status, but eventually the API began returning
                            // 404 HTTP response.. I keep this here just in case.
                            retrievedBeacon.status.equals(Beacon.STATUS_NOT_FOUND)) {

                        return registerAndActivateBeacon(apiBeacon);
                    } else {

                        // beacon already provisioned.. just complete
                        return Completable.complete();
                    }
                })

                .onErrorResumeNext(throwable -> {
                    if (((HttpException) throwable).code() == 404) {
                        return registerAndActivateBeacon(apiBeacon);
                    } else {
                        return Completable.error(throwable);
                    }
                })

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
