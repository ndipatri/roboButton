package com.ndipatri.iot.roboButton.services;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.IBinder;
import android.widget.Toast;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.events.StopAllButtonCommunicationsEvent;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.ndipatri.iot.roboButton.utils.StillnessDetector;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

/**
 * This synthesizes various system state to determine when we should be scanning for beacons
 * and when we should be scanning for buttons.
 */
public class SystemStateService extends Service {

    private static RoboLogger Log = new RoboLogger(SystemStateService.class);

    @Inject
    BusProvider bus;

    @Inject
    StillnessDetector stillnessDetector;

    @Inject
    BeaconDao beaconDao;

    @Inject
    ButtonDao buttonDao;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    protected BeaconDiscoveryProvider beaconDiscoveryProvider;

    @Inject
    protected ParticleCloudHelper particleCloudHelper;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();

        Log.d("onCreate()");

        ((RBApplication) getApplication()).getGraph().inject(this);

        bus.register(this);

        registerForScreenWakeBroadcast();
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

    @Override
    public void onDestroy() {
        super.onDestroy();

        Log.d("onDestroy()");

        beaconDiscoveryProvider.stopBeaconDiscovery();
        particleCloudHelper.unsubscribeFromCloudEvents();

        bus.post(new StopAllButtonCommunicationsEvent());
        bus.unregister(this);
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        screenStateFilter.addAction(Intent.ACTION_SCREEN_OFF);
        this.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("Screen state change");

            bus.post(new UserActivityEvent());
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

        Optional<Button> buttonOptional = buttonDao.getButton(toggleButtonStateRequest.buttonId);
        if (buttonOptional.isPresent()) {

            final Button button = buttonOptional.get();
            if (button.isEnabled()) {

                Button pendingButton = new Button(button);
                ButtonState desiredState;
                ButtonState pendingState;
                if (pendingButton.getState().equals(ButtonState.on)) {
                    desiredState = ButtonState.off;
                    pendingState = ButtonState.off_pending;
                } else {
                    desiredState = ButtonState.on;
                    pendingState = ButtonState.on_pending;
                }
                pendingButton.setState(pendingState);
                buttonDao.replaceButton(pendingButton);

                // This notifies local listeners that this button is in pending state
                bus.post(new ButtonUpdatedEvent());

                Button desiredButton = new Button(button);
                desiredButton.setState(desiredState);

                particleCloudHelper.updateButton(button, desiredButton).subscribe(
                        aVoid -> {},
                        throwable -> {
                            String msg = "Failed to update button state.";
                            Log.e(msg, throwable);
                            Toast.makeText(SystemStateService.this, msg, Toast.LENGTH_SHORT).show();
                        }
                );
            }
        }
    }

    @Subscribe
    public void onButtonEnabledStateRequest(ButtonEnabledStateRequest buttonEnabledStateRequest) {

        Optional<Button> buttonOptional = buttonDao.getButton(buttonEnabledStateRequest.buttonId);
        if (buttonOptional.isPresent()) {

            final Button button = buttonOptional.get();

            Button updatedButton = new Button(button);
            if (!button.isEnabled() && buttonEnabledStateRequest.enabled) {
                updatedButton.setState(ButtonState.off_pending);
            } else if (button.isEnabled() && !buttonEnabledStateRequest.enabled) {
                updatedButton.setState(ButtonState.disabled);
            }

            particleCloudHelper.updateButton(button, updatedButton).subscribe(
                    aVoid -> {
                        Toast.makeText(SystemStateService.this, "Updated 'enabled' button tate.", Toast.LENGTH_SHORT).show();
                    },
                    throwable -> {
                        Toast.makeText(SystemStateService.this, "Failed to update 'enabled' button state.", Toast.LENGTH_SHORT).show();
                    }
            );
        }
    }
}
