package com.ndipatri.iot.roboButton.apis.particle;

import android.content.Context;
import android.support.annotation.WorkerThread;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.ButtonStateChangeRequest;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import io.particle.android.sdk.cloud.ParticleCloudException;
import io.particle.android.sdk.cloud.ParticleCloudSDK;
import io.particle.android.sdk.cloud.ParticleDevice;
import io.particle.android.sdk.cloud.ParticleEvent;
import io.particle.android.sdk.cloud.ParticleEventHandler;
import rx.Observable;
import rx.android.schedulers.AndroidSchedulers;
import rx.schedulers.Schedulers;

public class ParticleCloudHelper {

    private static RoboLogger Log = new RoboLogger(ParticleCloudHelper.class);

    private BusProvider bus;

    private Context context;

    private ButtonDao buttonDao;

    private Long cloudSubscription = null;

    public ParticleCloudHelper(final BusProvider bus,
                               final ButtonDao buttonDao,
                               final Context context) {
        this.bus = bus;
        this.buttonDao = buttonDao;
        this.context = context;

        bus.register(this);
    }

    private Observable<Void> initParticleCloud() {
        return Observable.create((Observable.OnSubscribe<Void>) subscriber -> {
            try {
                ParticleCloudSDK.init(context);
                // NJD TODO - Eventually this needs to use 'Product' OAuth credentials, etc.
                // see https://docs.particle.io/guide/how-to-build-a-product/authentication/
                ParticleCloudSDK.getCloud().logIn("ndipatri@gmail.com", "w6d@Pj6Le17o");
            } catch (ParticleCloudException e) {
                Log.e("Exception while initializing Particle cloud.", e);
                subscriber.onError(e);
            }

            subscriber.onNext(null);
            subscriber.onCompleted();
        })

        .cache()
        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    // Idempotent
    public void subscribeToCloudEvents() {

        if (null == cloudSubscription) {

            // NJD TODO - For now assume these callbacks are NOT done on UI THread..
            // need to test this assertion.
            getSubscriptionToCloudEvents(new ParticleEventHandler() {
                @Override
                public void onEvent(String eventName, ParticleEvent particleEvent) {
                    Log.d(String.format("onEvent(): %s", particleEvent));

                    // NJD TODO - For now, use any event as an excuse to reload ParticleDevices
                    // into our local ButtonDao.....  Obviously, this will be too noisy for
                    // real purposes... but ok for now...
                    refreshLocalCacheWithCloudData().subscribe(aVoid -> {
                        bus.post(new ButtonUpdatedEvent());
                    });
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
                    Log.d("Successfully registered for Particle Cloud events (" + cloudSubscription + "').");

                    Log.d("Retrieving 'state-of-the-world'.");
                    refreshLocalCacheWithCloudData().subscribe(aVoid -> {
                        bus.post(new ButtonUpdatedEvent());
                    });
                },

                throwable -> {
                    Log.d("Unsuccessfully registered for Particle Cloud events (" + cloudSubscription + "').");
                });
        }
    }

    // Idempotent
    public void unsubscribeFromCloudEvents() {

        if (null != cloudSubscription) {

            initParticleCloud()
                .flatMap(aVoid -> Observable.create((Observable.OnSubscribe<Void>) subscriber -> {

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

                    subscriber.onNext(null);
                    subscriber.onCompleted();
                })

                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread()))

                .subscribe(
                    aVoid -> {
                        Log.d("Successfully unsubscribed from Particle Cloud.");
                    },

                    throwable -> {
                        Log.d("Unsuccessfully unsubscribed from Particle Cloud.");
                    });
        }
    }

    public Observable<Void> updateButton(final Button button) {
        return getDevice(button.getId())
            .flatMap(particleDevice -> Observable.create((Observable.OnSubscribe<Void>) subscriber -> {

                try {
                    int success = particleDevice.callFunction("setState", Arrays.asList(button.getState().description));
                    if (success != 1) {
                        subscriber.onError(new Exception("Function 'setState' was unsuccessful."));
                    }

                    success = particleDevice.callFunction("setAutoMode", Arrays.asList(button.isAutoModeEnabled() ? "true" : "false"));
                    if (success != 1) {
                        subscriber.onError(new Exception("Function 'setAutoMode' was unsuccessful."));
                    }

                    success = particleDevice.callFunction("setName", Arrays.asList(button.getName()));
                    if (success != 1) {
                        subscriber.onError(new Exception("Function 'setName' was unsuccessful."));
                    }

                    success = particleDevice.callFunction("setBeaconId", Arrays.asList(button.getAssociatedBeaconId()));
                    if (success != 1) {
                        subscriber.onError(new Exception("Function 'setBeaconId' was unsuccessful."));
                    }

                    subscriber.onNext(null);
                    subscriber.onCompleted();
                } catch (ParticleCloudException e) {
                    subscriber.onError(e);
                } catch (IOException e) {
                    subscriber.onError(e);
                } catch (ParticleDevice.FunctionDoesNotExistException e) {
                    subscriber.onError(e);
                }
            })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread()));
    }

    private Observable<Void> refreshLocalCacheWithCloudData() {

        return getButtonsFromCloud()

                // collect stream of cloud buttons into single list...
                .collect(() -> new ArrayList<Button>(),
                        (listOfParticleButtons, button) -> listOfParticleButtons.add(button))

                .flatMap(renderedButtons -> Observable.create((Observable.OnSubscribe<Void>) subscriber -> {
                    buttonDao.replaceButtons(renderedButtons);

                    subscriber.onNext(null);
                    subscriber.onCompleted();
                })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread()));
    }

    private Observable<Long> getSubscriptionToCloudEvents(final ParticleEventHandler handler) {
        return initParticleCloud()
                .flatMap(aVoid -> Observable.create((Observable.OnSubscribe<Long>) subscriber -> {

                    Long subscriptionId = null;
                    try {
                        // NJD TODO 'null' gives us ALL events. this might be too much.. not sure.
                        subscriptionId = ParticleCloudSDK.getCloud().subscribeToMyDevicesEvents("rb", handler);
                    } catch (IOException e) {
                        subscriber.onError(e);
                    }
                    subscriber.onNext(subscriptionId);
                    subscriber.onCompleted();
                })

                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread()));
    }

    private void updateLocalCacheWithLatestParticleDevices() {

        getButtonsFromCloud()

            // collect stream of cloud buttons into single list...
            .collect(() -> new ArrayList<Button>(),
                           (listOfParticleButtons, button) -> listOfParticleButtons.add(button))

              .subscribe(
                    buttonsFromCloud -> {
                        buttonDao.replaceButtons(buttonsFromCloud);
                    },

                    throwable -> {
                        Log.e("Exception retrieving latest particles devices from cloud.", throwable);
                    });
    }

    private Observable<Button> getButtonsFromCloud() {

        return initParticleCloud()
                .flatMap(aVoid -> getDevices())
                .flatMap(particleDevice -> renderButton(particleDevice))

                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<ParticleDevice> getDevices() {
        return Observable.create((Observable.OnSubscribe<ParticleDevice>) subscriber -> {

            List<ParticleDevice> deviceList;
            try {
                deviceList = ParticleCloudSDK.getCloud().getDevices();

                for (ParticleDevice device : deviceList) {
                    subscriber.onNext(device);
                }
            } catch (ParticleCloudException e) {
                subscriber.onError(e);
            }

            subscriber.onCompleted();
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<ParticleDevice> getDevice(String deviceId) {
        return Observable.create((Observable.OnSubscribe<ParticleDevice>) subscriber -> {

            ParticleDevice device;
            try {
                device = ParticleCloudSDK.getCloud().getDevice(deviceId);
                subscriber.onNext(device);
            } catch (ParticleCloudException e) {
                subscriber.onError(e);
            }

            subscriber.onCompleted();
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }

    private Observable<Button> renderButton(final ParticleDevice particleDevice) {

        return Observable.create((Observable.OnSubscribe<Button>) subscriber -> {

                boolean autoModeEnabled = false;
                try {
                    autoModeEnabled = particleDevice.getIntVariable("autoMode") > 0;
                } catch (ParticleDevice.VariableDoesNotExistException e) {
                    Log.e("Photon does not have 'autoMode' variable.  Assuming 'false' value.", e);
                } catch (Exception e) {
                    Log.e("Exception retrieving 'autoMode' variable for Photon. Assuming 'false' value.", e);
                }

                String associatedBeaconId = null;
                try {
                    associatedBeaconId = particleDevice.getStringVariable("beaconId");
                } catch (ParticleDevice.VariableDoesNotExistException e) {
                    Log.e("Photon does not have 'beaconId' variable.  Assuming null value.", e);
                } catch (Exception e) {
                    Log.e("Exception retrieving 'beaconId' variable.  Assuming null value.", e);
                }

                ButtonState state = ButtonState.OFFLINE;

                boolean particleConnected = particleDevice.isConnected();
                if (particleConnected) {

                    state = ButtonState.UNKNOWN;
                    try {
                        String buttonStateString = particleDevice.getStringVariable("state");

                        state = ButtonState.fromString(buttonStateString);
                    } catch (ParticleDevice.VariableDoesNotExistException e) {
                        Log.e("Photon does not have 'state' variable.  Assuming 'UNKNOWN' value.", e);
                    } catch (Exception e) {
                        Log.e("Exception retrieving 'autoModeEnabled' variable for Photon. Assuming 'false' value.", e);
                    }
                }

                subscriber.onNext(new Button(particleDevice.getID(), particleDevice.getName(), autoModeEnabled, state, associatedBeaconId));
                subscriber.onCompleted();
        })

        .subscribeOn(Schedulers.io())
        .observeOn(AndroidSchedulers.mainThread());
    }
}
