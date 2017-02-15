package com.ndipatri.iot.roboButton.apis.particle;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ButtonFoundEvent;
import com.ndipatri.iot.roboButton.events.UserRequestTimeoutEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import org.joda.time.DateTime;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.List;

import io.particle.android.sdk.cloud.ParticleCloudException;
import io.particle.android.sdk.cloud.ParticleCloudSDK;
import io.particle.android.sdk.cloud.ParticleDevice;
import io.particle.android.sdk.cloud.ParticleEvent;
import io.particle.android.sdk.cloud.ParticleEventHandler;
import io.reactivex.Completable;
import io.reactivex.CompletableEmitter;
import io.reactivex.CompletableOnSubscribe;
import io.reactivex.CompletableSource;
import io.reactivex.Observable;
import io.reactivex.ObservableEmitter;
import io.reactivex.ObservableOnSubscribe;
import io.reactivex.Single;
import io.reactivex.SingleEmitter;
import io.reactivex.SingleOnSubscribe;
import io.reactivex.android.schedulers.AndroidSchedulers;
import io.reactivex.functions.Cancellable;
import io.reactivex.functions.Function;
import io.reactivex.schedulers.Schedulers;
import io.realm.Realm;

public class ParticleCloudHelper {

    private static RoboLogger Log = new RoboLogger(ParticleCloudHelper.class);

    private static final long PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS = 15000;

    private BusProvider bus;

    private Context context;

    private Long cloudSubscription = null;

    private Handler auditHandler = null;
    private Runnable auditRunnable = null;

    public ParticleCloudHelper(final BusProvider bus,
                               final Context context) {
        this.bus = bus;
        this.context = context;

        auditHandler = new Handler(Looper.getMainLooper());
        auditRunnable = getAuditRunnable();

        bus.register(this);
    }

    private Completable initParticleCloud() {
        return Completable.create(new CompletableOnSubscribe() {
            @Override
            public void subscribe(CompletableEmitter subscriber) throws Exception {

                try {
                    ParticleCloudSDK.init(context);
                    // NJD TODO - Eventually this needs to use 'Product' OAuth credentials, etc.
                    // see https://docs.particle.io/guide/how-to-build-a-product/authentication/
                    ParticleCloudSDK.getCloud().logIn("ndipatri@gmail.com", "w6d@Pj6Le17o");

                    //ParticleCloudSDK.getCloud().signUpAndLogInWithCustomer("robobutton123@gmail.com", "vAztuHsjPH!6", "1775");
                } catch (ParticleCloudException e) {
                    Log.e("Exception while initializing Particle cloud.", e);
                    subscriber.onError(e);
                }

                subscriber.onComplete();
            }
        })

        .cache()
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    // Idempotent
    public void subscribeToCloudEvents() {

        if (null == cloudSubscription) {

            getSubscriptionToCloudEvents(new ParticleEventHandler() {
                @Override
                public void onEvent(String eventName, ParticleEvent particleEvent) {

                    String dataPayload = particleEvent.dataPayload;
                    Log.d(String.format("New Event: Raw payload is '%s'.", dataPayload));

                    // NJD TODO - This is a hack as we need to embed the 'eventName'
                    // in the payload.. 'eventName' is always coming back as 'message'...
                    if (null != dataPayload) {
                        int firstDelimIndex = dataPayload.indexOf("::");
                        if (firstDelimIndex > 0) {
                            eventName = dataPayload.substring(0, firstDelimIndex);
                            String adjustedDataPayload = dataPayload.substring(firstDelimIndex);

                            particleEvent = new ParticleEvent(particleEvent.deviceId,
                                    adjustedDataPayload,
                                    particleEvent.publishedAt,
                                    particleEvent.timeToLive);
                        }
                    }

                    Log.d(String.format("New Event: '%s' with data '%s'.", eventName, dataPayload));

                    CloudEventType cloudEventType = CloudEventType.fromString(eventName);

                    if (cloudEventType != CloudEventType.rbLog) {
                        refreshLocalCacheWithFromCloudEvent(cloudEventType, particleEvent).subscribe(

                            () -> Log.d("Local button information updated from cloud event."),

                            throwable -> Log.e("Failed to retrieve STOW button information from cloud event.", throwable));
                    }
                }

                @Override
                public void onEventError(Exception e) {
                    Log.e("onError()", e);
                }
            })

            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())

            .subscribe(

                cloudSubscription -> {
                    this.cloudSubscription = cloudSubscription;
                    Log.d("Successfully registered for Particle Cloud events ('" + cloudSubscription + "').");

                    Log.d("Retrieving 'state-of-the-world'.");
                    refreshLocalCacheWithFromCloudEvent(CloudEventType.rbSOTW, null).subscribe(

                        () -> Log.d("STOW button information updated from cloud event."),

                        throwable -> Log.e("Failed to retrieve STOW button information from cloud event.", throwable));
                },

                throwable -> {
                    Log.d("Unsuccessfully registered for Particle Cloud events (" + cloudSubscription + "').");
                });
        }
    }

    // Idempotent
    public void unsubscribeFromCloudEvents() {

        if (null != cloudSubscription) {

            initParticleCloud().andThen(

                    Completable.create(new CompletableOnSubscribe() {
                        @Override
                        public void subscribe(CompletableEmitter subscriber) throws Exception {

                            if (cloudSubscription == null) {
                                Log.d("Already unsubscribed from Particle Cloud.");
                            } else {

                                try {
                                    ParticleCloudSDK.getCloud().unsubscribeFromEventWithID(cloudSubscription.longValue());
                                } catch (ParticleCloudException e) {
                                    subscriber.onError(e);
                                }
                                cloudSubscription = null;
                            }

                            subscriber.onComplete();
                        }
                    })
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
            )

            .subscribe(
                () -> Log.d("Successfully unsubscribed from Particle Cloud."),

                throwable -> Log.d("Unsuccessfully unsubscribed from Particle Cloud."));
        }
    }

    // Please be sure the passed Button is a DTO (detached) not DAO (attached to Realm)
    public Completable updateButton(final Button updatedButton) {
        return getDevice(updatedButton.getId())
                .flatMapCompletable(particleDevice ->

                        Completable.create(subscriber -> {

                            Realm realm = Realm.getDefaultInstance();

                            Button oldButton = realm.where(Button.class).equalTo("id", updatedButton.getId()).findFirst();
                            if (null != oldButton) {

                                try {
                                    boolean stateChanged =
                                            !updatedButton.getState().equals(oldButton.getState()) ||
                                            !updatedButton.getSwitchMode().equals(oldButton.getSwitchMode());

                                    // First we createOrUpdate information locally persisted.
                                    realm.executeTransaction(realm1 -> {
                                        oldButton.setAssociatedBeaconId(updatedButton.getAssociatedBeaconId());
                                        oldButton.setAutoMode(updatedButton.isAutoMode());
                                        oldButton.setSwitchMode(updatedButton.getSwitchMode());
                                        oldButton.setState(updatedButton.getState());
                                        oldButton.setIsNearby(updatedButton.isNearby());

                                        realm1.copyToRealmOrUpdate(oldButton);
                                    });

                                    if (stateChanged) {

                                        // Check for 'pending' state changes. Need to transform these
                                        // before sending to Particle Cloud... If the change
                                        // actually succeeds, we'll get a notification and update
                                        // our local persistence layer then
                                        // (e.g. convert 'off_pending' to 'off')
                                        boolean pendingState = false;
                                        if (updatedButton.getState().equals(ButtonState.on_pending.name())) {
                                            updatedButton.setState(ButtonState.on.name());
                                            pendingState = true;
                                        } else if (updatedButton.getState().equals(ButtonState.off_pending.name())) {
                                            updatedButton.setState(ButtonState.off.name());
                                            pendingState = true;
                                        }
                                        String updatedButtonStateString = renderPayloadFromButton(updatedButton);

                                        Log.d("Setting state: '" + updatedButtonStateString + "'...");
                                        if (pendingState) {
                                            scheduleButtonTimeoutAudit();
                                        }
                                        int success = particleDevice.callFunction("updateState", Arrays.asList(updatedButtonStateString));
                                        if (success != 1) {
                                            subscriber.onError(new Exception("Function 'updateState' was unsuccessful."));
                                        }
                                    } else {
                                        Log.d("No change in state detected.. Not requesting Particle cloud state change.");
                                    }
                                } catch (ParticleCloudException | IOException | ParticleDevice.FunctionDoesNotExistException e) {
                                    subscriber.onError(e);
                                }

                                if (oldButton.getName() == null || !oldButton.getName().equals(updatedButton.getName())) {
                                    // we don't want a name change failure to interrupt our state change
                                    // operation .. so only do this when necessary!

                                    try {
                                        // The 'setName' particleDevice function is purely a cloud function, so if
                                        // it succeeds we can assume this new value immediately.
                                        particleDevice.setName(updatedButton.getName());

                                        realm.executeTransaction(realm1 -> {
                                            oldButton.setName(updatedButton.getName());
                                            realm1.copyToRealmOrUpdate(oldButton);
                                        });
                                    } catch (ParticleCloudException e) {
                                        subscriber.onError(e);
                                    }
                                }
                            }

                            realm.close();

                            subscriber.onComplete();
                        })

                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                );
    }

    private Completable refreshLocalCacheWithFromCloudEvent(final CloudEventType cloudEventType, final ParticleEvent particleEvent) {

        // By default, we might communicate back to the cloud to retrieve ALL buttons
        // and refresh our local cache...
        Completable refreshCompletable = refreshStateOfTheWorld();

        // but first, we see if this default action should be superceded...

        if (cloudEventType == CloudEventType.rbState) {

            // Our cloud event is specific enough that we can simply createOrUpdate our local cache
            // directly.
            Realm realm = Realm.getDefaultInstance();
            Button existingButton = realm.where(Button.class).equalTo("id", particleEvent.deviceId).findFirst();
            realm.close();

            if (null != existingButton) {
                refreshCompletable = Completable.create(new CompletableOnSubscribe() {
                    @Override
                    public void subscribe(CompletableEmitter subscriber) throws Exception {

                        Realm thisRealm = Realm.getDefaultInstance();
                        Button updatedButton = thisRealm.where(Button.class).equalTo("id", particleEvent.deviceId).findFirst();

                        thisRealm.executeTransaction(realm1 -> {
                            updateButtonWithCompositeState(updatedButton, particleEvent.dataPayload);
                            realm1.copyToRealmOrUpdate(updatedButton);
                        });

                        Log.d("Local button updated with new state '" + updatedButton.getState() + "'.");

                        thisRealm.close();

                        subscriber.onComplete();
                    }
                });
            } else {
                Log.d("Received createOrUpdate for unknown button.  Refreshing state of the world...");
                refreshCompletable = refreshStateOfTheWorld();
            }
        }

        // Now actually subscribe to the type of refresh we've chosen...
        return refreshCompletable
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    protected Completable refreshStateOfTheWorld() {

        return getButtonsFromCloud()
                .flatMapCompletable(new Function<Button, CompletableSource>() {
                    @Override
                    public CompletableSource apply(Button renderedButton) throws Exception {

                        return Completable.create(new CompletableOnSubscribe() {

                            @Override
                            public void subscribe(CompletableEmitter subscriber) throws Exception {

                                Log.d("Rendered Button: '" + renderedButton + "'.");

                                Realm realm = Realm.getDefaultInstance();

                                // We need to copy over all locally persisted information onto new set
                                // of buttons from cloud..
                                // These cloud buttons are un-attached to Realm...
                                Button localButton = realm.where(Button.class).equalTo("id", renderedButton.getId()).findFirst();
                                if (null != localButton) {
                                    renderedButton.setAssociatedBeaconId(localButton.getAssociatedBeaconId());
                                    renderedButton.setAutoMode(localButton.isAutoMode());
                                    renderedButton.setIsNearby(localButton.isNearby());
                                    renderedButton.setSwitchMode(localButton.getSwitchMode());
                                }

                                realm.executeTransaction(realm1 -> {
                                    realm1.copyToRealmOrUpdate(renderedButton);

                                    // NJD TODO - For some reason, i can't get the realm.addChangeListener()
                                    // in MainActivity to pick up this change.. so using Otto Bus for now!
                                    bus.post(new ButtonFoundEvent());
                                });

                                realm.close();

                                subscriber.onComplete();
                            }
                        })

                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread());
                    }
                });
    }

    private Single<Long> getSubscriptionToCloudEvents(final ParticleEventHandler handler) {
        return initParticleCloud()
                .andThen(
                    Single.create(new SingleOnSubscribe<Long>() {
                        @Override
                        public void subscribe(SingleEmitter<Long> subscriber) throws Exception {
                            Long subscriptionId = null;
                            try {
                                subscriptionId = ParticleCloudSDK.getCloud().subscribeToMyDevicesEvents(null, handler);
                            } catch (IOException e) {
                                subscriber.onError(e);
                            }

                            subscriber.onSuccess(subscriptionId);
                        }
                    })
                    .subscribeOn(Schedulers.io())
                    .observeOn(AndroidSchedulers.mainThread())
                );
    }

    private Observable<Button> getButtonsFromCloud() {

        return initParticleCloud()
                .andThen(getDevices())
                .flatMap(particleDevice -> renderButton(particleDevice).toObservable())
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<ParticleDevice> getDevices() {
        return Observable.create(new ObservableOnSubscribe<ParticleDevice>() {

            @Override
            public void subscribe(ObservableEmitter<ParticleDevice> subscriber) throws Exception {

                List<ParticleDevice> deviceList;
                try {
                    deviceList = ParticleCloudSDK.getCloud().getDevices();

                    for (ParticleDevice device : deviceList) {
                        subscriber.onNext(device);
                    }
                } catch (ParticleCloudException e) {
                    subscriber.onError(e);
                }

                subscriber.onComplete();
            }
        })

        .subscribeOn(Schedulers.io())
        .observeOn(io.reactivex.android.schedulers.AndroidSchedulers.mainThread());
    }

    private Single<ParticleDevice> getDevice(String deviceId) {
        return initParticleCloud()
                .andThen(
                        Single.create(new SingleOnSubscribe<ParticleDevice>() {
                            @Override
                            public void subscribe(SingleEmitter<ParticleDevice> subscriber) throws Exception {
                                ParticleDevice device = null;
                                try {
                                    device = ParticleCloudSDK.getCloud().getDevice(deviceId);
                                } catch (ParticleCloudException e) {
                                    subscriber.onError(e);
                                }

                                subscriber.onSuccess(device);
                            }
                        })
                        .subscribeOn(Schedulers.io())
                        .observeOn(AndroidSchedulers.mainThread())
                );
    }

    private Single<Button> renderButton(final ParticleDevice particleDevice) {

        return Single.create(new SingleOnSubscribe<Button>() {
            @Override
            public void subscribe(SingleEmitter<Button> subscriber) throws Exception {

                String deviceName = "unknown";
                try {
                    deviceName = particleDevice.getName();
                    Log.d("Rendering button for '" + deviceName + "'.");

                    Button renderedButton = new Button();
                    renderedButton.setId(particleDevice.getID());
                    renderedButton.setName(deviceName);

                    if (particleDevice.isConnected()) {
                        if (particleDevice.getVariables().keySet().contains("state")) {
                            String compositeState = particleDevice.getStringVariable("state");
                            Log.d("Composite state for '" + deviceName + "'is '" + compositeState + "'. ");
                            updateButtonWithCompositeState(renderedButton, compositeState);
                        } else {

                            Log.d("Skipping button '" + deviceName + "'. Not a valid RoboButton.");
                            return;
                        }
                    } else {
                        renderedButton.setState(ButtonState.offline.name());
                    }

                    Log.d("Button rendered.");
                    subscriber.onSuccess(renderedButton);

                } catch (Exception e) {
                    Log.e("Error while rendering button '" + deviceName + ".  Ignoring.");
                }
            }
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    // Composite state looks like:
    // :: <state> :: <mode> ::
    private void updateButtonWithCompositeState(Button button, String compositeState) {

        // NJD TODO - eventually we might bring other comopsite data in (e.g. state2? or
        // analog range values for servos
        String[] payloadArray = compositeState.split("::");
        button.setState(payloadArray[1]);
    }

    // Keep in mind this payload is limited by the Particle Cloud API to be 63 characters
    // in length...
    private String renderPayloadFromButton(Button button) {

        String stateString = button.getState();
        String modeString = button.getSwitchMode();

        return  "::" +
                stateString + "::" +
                modeString + "::";
    }

    public enum CloudEventType {
        rbSOTW,
        rbState,
        rbLog,
        ;

        public static CloudEventType fromString(String eventName) {
            for (CloudEventType cloudEvent : values()) {
                if (eventName.equals(cloudEvent.name())) {
                    return cloudEvent;
                }
            }

            return rbSOTW;
        }
    }

    private Realm getRealmInstance() {
        return Realm.getDefaultInstance();
    }

    // We look for any buttons that have been in a 'pending' state for too long.
    private void scheduleButtonTimeoutAudit() {

        // If we already have a pending audit, clear it out...
        auditHandler.removeCallbacks(auditRunnable);

        auditRunnable = () -> {
            Realm realm = Realm.getDefaultInstance();

            realm.executeTransactionAsync(bgRealm -> {
                Collection<Button> pendingButtons = Button.getAllButtonsInPendingState(bgRealm);

                for (Button pendingButton : pendingButtons) {

                    Date lastStateChangeRequested = pendingButton.getLastStateChangeRequested();
                    long pendingDuration = DateTime.now().getMillis() - lastStateChangeRequested.getTime();
                    if (pendingDuration > PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS) {

                        Log.d("Pending button has expired.  Reverting!");
                        if (pendingButton.getState().equals(ButtonState.off_pending.name())) {
                            pendingButton.setState(ButtonState.on.name());
                        } else if (pendingButton.getState().equals(ButtonState.on_pending.name())) {
                            pendingButton.setState(ButtonState.off.name());
                        }

                        bgRealm.copyToRealmOrUpdate(pendingButton);

                        bus.post(new UserRequestTimeoutEvent());
                    }
                }
            });
            realm.close();
        };

        auditHandler.postDelayed(auditRunnable, PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS + 100);
    }

    private Runnable getAuditRunnable() {
        return () -> {
            Realm realm = Realm.getDefaultInstance();

            realm.executeTransactionAsync(bgRealm -> {
                Collection<Button> pendingButtons = Button.getAllButtonsInPendingState(bgRealm);

                for (Button pendingButton : pendingButtons) {

                    Date lastStateChangeRequested = pendingButton.getLastStateChangeRequested();
                    long pendingDuration = DateTime.now().getMillis() - lastStateChangeRequested.getTime();
                    if (pendingDuration > PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS) {

                        Log.d("Pending button has expired.  Reverting!");
                        if (pendingButton.getState().equals(ButtonState.off_pending.name())) {
                            pendingButton.setState(ButtonState.on.name());
                        } else if (pendingButton.getState().equals(ButtonState.on_pending.name())) {
                            pendingButton.setState(ButtonState.off.name());
                        }

                        bgRealm.copyToRealmOrUpdate(pendingButton);

                        bus.post(new UserRequestTimeoutEvent());
                    }
                }
                realm.close();
            });
        };
    }
}
