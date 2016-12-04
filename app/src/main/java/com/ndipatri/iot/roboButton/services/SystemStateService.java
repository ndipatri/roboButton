package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.IBinder;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.StopAllButtonCommunicationsEvent;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.events.UserRequestTimeoutEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationEngine;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;
import com.squareup.otto.Subscribe;

import org.joda.time.DateTime;

import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

import javax.inject.Inject;

import io.realm.Realm;

/**
 * This synthesizes various system state to determine when we should be scanning for beacons
 * and when we should be scanning for buttons.
 */
public class SystemStateService extends Service {

    private static RoboLogger Log = new RoboLogger(SystemStateService.class);

    private static final long PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS = 2000;

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    @Inject
    BeaconDao beaconDao;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Inject
    protected NotificationEngine notificationEngine;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private Realm realm;

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        realm = Realm.getDefaultInstance();

        bus.register(this);

        notificationEngine.start();

        registerForScreenWakeBroadcast();
        registerForBluetoothBroadcast();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        particleCloudHelper.unsubscribeFromCloudEvents();

        bus.post(new StopAllButtonCommunicationsEvent());

        realm.close();
        bus.unregister(this);

        notificationEngine.stop();

        unregisterForScreenWakeBroadcast();
        unregisterForBluetoothBroadcast();
    }

    // Recall that this can be called multiple times during the lifetime of the app...
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        Log.d("onStartCommand()");

        configureProvidersBasedOnSystemStateChange();

        return START_STICKY;
    }

    protected void configureProvidersBasedOnSystemStateChange() {

        boolean shouldSearchForButtons = false;
        boolean shouldSearchForBeacons = false;
        boolean isScreenOn = RBApplication.getInstance().isScreenOn();

        if (bluetoothProvider.isBluetoothSupported() &&
            bluetoothProvider.isBluetoothEnabled() &&
            (isScreenOn || stillnessDetector.inMotion())) {

            shouldSearchForBeacons = true;
        }

        if (!RBApplication.getInstance().getProximalContextEnabled()) {
            if (isScreenOn) {
                shouldSearchForButtons = true;
            }
        } else {

            if (isScreenOn || stillnessDetector.inMotion()) {

                // and screen is on or we're moving ...

                Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                boolean isBeaconNearby = closestBeaconOptional.isPresent();
                if (isBeaconNearby) {
                    // and we're near a beacon...
                    shouldSearchForButtons = true;
                }
            }
        }

        if (shouldSearchForButtons) {
            particleCloudHelper.subscribeToCloudEvents();
        } else {
            particleCloudHelper.unsubscribeFromCloudEvents();
        }

        if (shouldSearchForBeacons) {
            beaconDiscoveryProvider.startBeaconDiscovery();
        } else {
            beaconDiscoveryProvider.stopBeaconDiscovery();
        }
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        this.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    private void registerForBluetoothBroadcast() {
        IntentFilter filter1 = new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED);
        this.registerReceiver(bluetoothReceiver, filter1);
    }

    private void unregisterForScreenWakeBroadcast() {
        this.unregisterReceiver(screenWakeReceiver);
    }

    private void unregisterForBluetoothBroadcast() {
        this.unregisterReceiver(bluetoothReceiver);
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            bus.post(new UserActivityEvent());
        }
    };

    private final BroadcastReceiver bluetoothReceiver = new BroadcastReceiver() {

        @Override
        public void onReceive(Context context, Intent intent) {
            final String action = intent.getAction();

            if (action.equals(BluetoothAdapter.ACTION_STATE_CHANGED)) {
                final int state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR);
                switch(state) {

                    case BluetoothAdapter.STATE_OFF:
                        break;

                    case BluetoothAdapter.STATE_TURNING_OFF:
                        Log.d("bluetooth adapter turned off.. restarting");
                        new Handler().postDelayed(() -> {
                            BluetoothAdapter.getDefaultAdapter().enable();
                        }, 500);
                        break;

                    case BluetoothAdapter.STATE_ON:
                        break;

                    case BluetoothAdapter.STATE_TURNING_ON:
                        break;
                }
            }
        }
    };

    @Subscribe
    public void onUserActivityEvent(UserActivityEvent userActivityEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBeaconFound(BeaconFoundEvent beaconFoundEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBeaconLost(BeaconLostEvent beaconLostEvent) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onBluetoothStateChange(BluetoothStateChangeEvent event) {
        configureProvidersBasedOnSystemStateChange();
    }

    @Subscribe
    public void onToggleButtonStateRequest(ToggleButtonStateRequest toggleButtonStateRequest) {

        scheduleButtonTimeoutAudit();

        Button existingButton = realm.where(Button.class).equalTo("id", toggleButtonStateRequest.buttonId).findFirst();

        if (null != existingButton) {

            final String currentButtonState = existingButton.getState();

            if (existingButton.isEnabled()) {

                realm.executeTransactionAsync(bgRealm -> {

                    ButtonState pendingState;
                    if (currentButtonState.equals(ButtonState.on.name())) {
                        pendingState = ButtonState.off_pending;
                    } else {
                        pendingState = ButtonState.on_pending;
                    }

                    Button button = bgRealm.where(Button.class).equalTo("id", toggleButtonStateRequest.buttonId).findFirst();
                    button.setState(pendingState.name());
                    bgRealm.copyToRealmOrUpdate(button);

                    // We're now using this as a simple DTO.. not a DAO..
                    Button detachedButton = bgRealm.copyFromRealm(button);

                    ButtonState desiredState;
                    if (currentButtonState.equals(ButtonState.on.name())) {
                        desiredState = ButtonState.off;
                    } else {
                        desiredState = ButtonState.on;
                    }

                    detachedButton.setState(desiredState.name());

                    particleCloudHelper.updateButton(detachedButton).subscribe(
                            aVoid -> {
                            },
                            throwable -> {
                                String msg = "Failed to toggle remote button state.";
                                Log.e(msg, throwable);
                                Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
                            });
                }, throwable -> {
                    String msg = "Failed to toggle local button state.";
                    Log.e(msg, throwable);
                    Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
                });
            }
        }
    }

    // We look for any buttons that have been in a 'pending' state for too long.
    private void scheduleButtonTimeoutAudit() {

        new Handler().postDelayed(() -> realm.executeTransactionAsync(bgRealm -> {
            Collection<Button> pendingButtons = Button.getAllButtonsInPendingState(bgRealm);

            for (Button pendingButton : pendingButtons) {

                Date lastStateChangeRequested = pendingButton.getLastStateChangeRequested();
                long pendingDuration = DateTime.now().getMillis() - lastStateChangeRequested.getTime();
                if (pendingDuration > PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS) {

                    Log.d("Pending button has expired.  Reverting!");
                    if (pendingButton.getState().equals(ButtonState.off_pending.name())) {
                        pendingButton.setState(ButtonState.on.name());
                    } else
                    if (pendingButton.getState().equals(ButtonState.on_pending.name())) {
                        pendingButton.setState(ButtonState.off.name());
                    }

                    bgRealm.copyToRealmOrUpdate(pendingButton);

                    bus.post(new UserRequestTimeoutEvent());
                }
            }
        }), PENDING_BUTTON_STATE_CHANGE_THRESHOLD_MILLIS + 100);
    }

    @Subscribe
    public void onButtonEnabledStateRequest(final ButtonEnabledStateRequest buttonEnabledStateRequest) {

        Button button = realm.where(Button.class).equalTo("id", buttonEnabledStateRequest.buttonId).findFirst();

        if (null != button) {

            realm.executeTransactionAsync(bgRealm -> {

                Button button1 = bgRealm.where(Button.class).equalTo("id", buttonEnabledStateRequest.buttonId).findFirst();
                button1.enableButton(buttonEnabledStateRequest.enabled);
                bgRealm.copyToRealmOrUpdate(button1);

                // We're now using this as a simple DTO.. not a DAO..
                Button detachedButton = bgRealm.copyFromRealm(button1);
                particleCloudHelper.updateButton(detachedButton).subscribe(
                        aVoid -> {
                            Toast.makeText(SystemStateService.this, "Updated 'enabled' button state.", Toast.LENGTH_SHORT).show();
                        },
                        throwable -> {
                            Toast.makeText(SystemStateService.this, "Failed to update 'enabled' remote button state.", Toast.LENGTH_SHORT).show();
                        }
                );
            }, throwable -> {
                String msg = "Failed to toggle local button state.";
                Log.e(msg, throwable);
                Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
            });
        }
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        updateAutoStateOfAllButtons();
    }

    @Subscribe
    public void onBeaconLostEvent(BeaconLostEvent beaconLostEvent) {
        updateAutoStateOfAllButtons();
    }

    // Unfortunately, we need to keep state of for buttons that are currently
    // in range.. so we can detect when a button has only just moved out of
    // or into range... (our button persistence layer only indicates 'current' state)
    // Thus, we need our own local hysterisis.
    private Set<Button> inRangeButtons = new HashSet<>();

    private void updateAutoStateOfAllButtons() {
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
        if (closestBeaconOptional.isPresent()) {

            EddystoneBeacon closestBeacon = closestBeaconOptional.get();

            Log.d("Beacon '" + closestBeacon + "' is in range.");

            Collection<Button> relevantButtons = Button.getAllConnectedButtonsForBeacon(realm, closestBeacon);
            Set<Button> newInRangeButtons = new HashSet<>();

            // For each button associated with the 'in-range' beacon ...
            for (Button originalButton : relevantButtons) {

                Log.d("Evaluating request for in-range button: '" + originalButton + "'.");
                newInRangeButtons.add(originalButton);

                if (RBApplication.getInstance().getProximalContextEnabled() &&
                    RBApplication.getInstance().getAutoModeEnabled() &&
                    originalButton.isAutoModeEnabled() &&
                    !inRangeButtons.contains(originalButton) &&
                    originalButton.getState().equals(ButtonState.off.name())) {

                    Log.d("Sending 'on' request for in-range button: '" + originalButton + "'.");

                    // We're now using this as a simple DTO.. not a DAO..
                    Button detachedButton = realm.copyFromRealm(originalButton);
                    detachedButton.setState(ButtonState.on.name());

                    final String buttonName = detachedButton.getName();

                    particleCloudHelper.updateButton(detachedButton).subscribe(
                            aVoid -> {
                            },
                            throwable -> {
                                Toast.makeText(RBApplication.getInstance().getApplicationContext(),
                                        "Failed to 'auto-on' button '" + buttonName + "'.",
                                        Toast.LENGTH_SHORT).show();
                            }
                    );
                }
            }

            // Now process any buttons that have gone out of range of the current beacon
            Set<Button> outOfRangeButtons = new HashSet<>(inRangeButtons);
            outOfRangeButtons.removeAll(newInRangeButtons);

            inRangeButtons = newInRangeButtons;

            updateAutoStateOfOutOfRangeButtons(outOfRangeButtons);
        } else {
            Log.d("No Beacons are in range.");

            updateAutoStateOfOutOfRangeButtons(new HashSet<>(inRangeButtons));
            inRangeButtons.clear();
        }
    }

    private void updateAutoStateOfOutOfRangeButtons(Set<Button> outOfRangeButtons) {
        for (Button noLongerInRangeButton : outOfRangeButtons) {
            if (RBApplication.getInstance().getProximalContextEnabled() &&
                RBApplication.getInstance().getAutoModeEnabled() &&
                noLongerInRangeButton.isAutoModeEnabled() &&
                noLongerInRangeButton.getState().equals(ButtonState.on.name())) {

                // We're now using this as a simple DTO.. not a DAO..
                Button detachedButton = realm.copyFromRealm(noLongerInRangeButton);
                detachedButton.setState(ButtonState.off.name());

                Log.d("Sending 'off' request for out-of-range button: '" + detachedButton + "'.");

                particleCloudHelper.updateButton(detachedButton).subscribe(
                        aVoid -> {},
                        throwable -> {
                            Toast.makeText(RBApplication.getInstance().getApplicationContext(),
                                    "Failed to 'auto-off' button '" + noLongerInRangeButton.getName() + "'.",
                                    Toast.LENGTH_SHORT).show();
                        }
                );
            }
        }
    }
}