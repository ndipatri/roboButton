package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothDisabledEvent;
import com.ndipatri.iot.roboButton.events.ButtonLostEvent;
import com.ndipatri.iot.roboButton.events.ButtonStateChangeRequest;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.events.MonitoringServiceDestroyedEvent;
import com.ndipatri.iot.roboButton.events.ToggleAllButtonsRequest;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import java.util.Set;

import javax.inject.Inject;

/**
 * This class communicates with a specific button.
 *
 * When a new button state is received from a connected button, we call this 'localButtonState'.
 *
 * Implementations are expected to call 'setLocalButtonState(ButtonState)' when a new remote
 * button state has been detected.
 *
 * When localButtonState changes, this class updates the local BeaconDao for use by other application components,
 * emits an Android Notification, and emits a 'ButtonUpdatedEvent' event on the Otto bus.
 *
 * This class detects a 'screen wake' broadcast and emits an Android Notification reflecting the current state of this
 * button.
 *
 * When all nearby Beacons are lost (@see BeaconLostEvent) or if the MonitoringService is
 * destroyed (@see MonitoringServiceDestroyedEvent), this class will shutdown button communications.
 *
 * If a button state change request is received (@see ButtonStateChangeRequest, @see ToggleButtonStateRequest), this
 * class will call the implementation of the 'requestRemoteStateChange' method which will, presumably, send a new state quest to the
 * connected button.
 *
 */
public abstract class ButtonCommunicator {

    private static RoboLogger Log = new RoboLogger(ButtonCommunicator.class);

    protected abstract void requestRemoteStateChange(ButtonState buttonState);
    protected abstract void startCommunicating();
    protected abstract void stopCommunicating();

    protected ButtonState lastNotifiedState;

    @Inject
    BusProvider bus;

    @Inject
    BluetoothProvider bluetoothProvider;

    @Inject
    ButtonDao buttonDao;

    @Inject
    BeaconDao beaconDao;

    @Inject
    ProximityBeaconHelper proximityBeaconHelper;

    @Inject
    NotificationHelper notificationHelper;

    protected boolean inBackground = false;

    protected String buttonId;

    protected BluetoothDevice bluetoothDevice;

    protected Context context;

    private BusProxy busProxy = new BusProxy();

    public ButtonCommunicator(final Context context,
                              final BluetoothDevice bluetoothDevice,
                              final String buttonId) {

        Log.d("Starting button communicator for '" + buttonId + "'.");

        this.context = context;
        this.buttonId = buttonId;
        this.bluetoothDevice = bluetoothDevice;

        RBApplication.getInstance().getGraph().inject(this);

        Button button = createOrUpdateButton(buttonId);

        retrieveButtonNameFromCloud(button);
    }

    protected Button createOrUpdateButton(final String buttonAddress) {

        Button discoveredButton;

        Optional<Button> persistedButton = getButton();

        if (persistedButton.isPresent()) {
            discoveredButton = persistedButton.get();
        } else {
            discoveredButton = new Button(buttonAddress, buttonAddress, true);
        }
        discoveredButton.setState(ButtonState.CONNECTING);

        buttonDao.createOrUpdateButton(discoveredButton);

        return discoveredButton;
    }

    protected void start() {

        bus.register(busProxy);

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            setButtonPersistedState(ButtonState.CONNECTING);

            registerForScreenWakeBroadcast();
            startCommunicating();
        } else {
            bus.post(new BluetoothDisabledEvent());
            stop();
        }
    }

    protected void stop() {
        Log.d("stop()");

        Button button = getButton().get();

        if (isAutoModeEnabled() &&
            button.isAutoModeEnabled() &&
            (ButtonState.ON.equals(button.getState()) || ButtonState.ON_PENDING.equals(button.getState()))) {

            Log.d("Auto Shutdown!");
            requestRemoteStateChange(ButtonState.OFF);

            // defer stopping until we turn button off
            setButtonPersistedState(ButtonState.WAITING_FOR_AUTO_OFF);
            return;
        }

        unRegisterForScreenWakeBroadcast();

        postButtonLostEvent(buttonId);

        notificationHelper.clearNotification(getButton().get());

        stopCommunicating();

        setLocalButtonState(ButtonState.OFFLINE);

        bus.unregister(busProxy);
    }

    protected void setLocalButtonState(final ButtonState remoteState) {

        Log.d("setLocalButtonState(): " + remoteState);

        Button button = getButton().get();

        if (ButtonState.WAITING_FOR_AUTO_OFF.equals(button.getState()) &&
            ButtonState.OFF.equals(remoteState)) {

            // We've been waiting for button to turn off, now we can
            // stop this communicator.
            stop();
            return;
        }

        setAutoOnIfApplicable(remoteState);
        setButtonPersistedState(remoteState);
        updateButtonStateNotificationIfChanged();
    }

    private void setAutoOnIfApplicable(final ButtonState remoteState) {

        Button button = getButton().get();

        if (button.getState().isCommunicating &&
            isAutoModeEnabled() &&
            button.isAutoModeEnabled() &&
            ButtonState.OFF.equals(remoteState)) {

            // Now that we've established we can communicate with newly discovered
            // button, let's set its auto-state....
            new Handler(context.getMainLooper()).postDelayed(new Runnable() {
                @Override
                public void run() {
                    requestRemoteStateChange(ButtonState.ON);
                }
            }, 5000);

        }
    }

    protected void setButtonPersistedState(ButtonState buttonState) {
        Button button = getButton().get();
        button.setState(buttonState);
        buttonDao.createOrUpdateButton(button);
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().getAutoModeEnabledFlag();
    }

    protected void postButtonUpdatedEvent(final String buttonId) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new ButtonUpdatedEvent(buttonId));
            }
        });
    }

    protected void postButtonLostEvent(final String buttonId) {
        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.post(new ButtonLostEvent(buttonId));
            }
        });
    }

    protected Optional<Button> getButton() {
        return buttonDao.getButton(buttonId);
    }

    private class BusProxy {

        @Subscribe
        public void onBeaconLost(final BeaconLostEvent event) {
            // See if all beacons have been lost...
            Set<EddystoneBeacon> beacons = beaconDao.getNearbyBeacons();
            if (beacons.isEmpty()) {
                stop();
                notificationHelper.clearAllNotifications();
            }
        }

        @Subscribe
        public void onMonitoringServiceDestroyedEvent(final MonitoringServiceDestroyedEvent event) {
            stop();
        }

        @Subscribe
        public void onApplicationFocusChangeEvent(final ApplicationFocusChangeEvent event) {
            // TODO - currently not using this w.r.t. our comms with LightBlue Bean
            inBackground = event.inBackground;
        }

        @Subscribe
        public void onToggleButtonStateRequest(final ToggleButtonStateRequest event) {
            if (event.buttonId.equals(ButtonCommunicator.this.buttonId)) {
                toggleButtonState();
            }
        }

        @Subscribe
        public void onToggleAllButtonsRequest(final ToggleAllButtonsRequest event) {
            toggleButtonState();
        }

        @Subscribe
        public void onButtonStateChangeRequest(final ButtonStateChangeRequest event) {
            Log.d("onButtonStateChangeRequest()");
            if (event.buttonId.equals(ButtonCommunicator.this.buttonId)) {
                requestRemoteStateChange(event.requestedButtonState);
            }
        }

        @Subscribe
        public void onApplicationFocusChanged(final ApplicationFocusChangeEvent event) {
            if (event.inBackground) {
                updateButtonStateNotificationIfChanged(true);
            } else {
                notificationHelper.clearAllNotifications();
            }
        }
    }

    protected void toggleButtonState() {
        ButtonState requestedButtonState = getButton().get().getState();

        if (requestedButtonState.value) {
            requestedButtonState = ButtonState.OFF;
        } else {
            requestedButtonState = ButtonState.ON;
        }

        requestRemoteStateChange(requestedButtonState);
    }

    private void registerForScreenWakeBroadcast() {
        IntentFilter screenStateFilter = new IntentFilter();
        screenStateFilter.addAction(Intent.ACTION_SCREEN_ON);
        context.registerReceiver(screenWakeReceiver, screenStateFilter);
    }

    private void unRegisterForScreenWakeBroadcast() {
        context.unregisterReceiver(screenWakeReceiver);
    }

    private BroadcastReceiver screenWakeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            Log.d("onReceive()");
            updateButtonStateNotificationIfChanged();
        }
    };

    protected void updateButtonStateNotificationIfChanged() {
        updateButtonStateNotificationIfChanged(false);
    }

    protected void updateButtonStateNotificationIfChanged(boolean force) {

        Button button = getButton().get();

        if (RBApplication.getInstance().isBackgrounded() &&
                (force || lastNotifiedState == null || button.getState() != lastNotifiedState)) {

            if (!button.getState().uiClickable) {
                notificationHelper.clearNotification(button);
            } else{
                lastNotifiedState = button.getState();
                notificationHelper.sendNotification(button);
            }
        }
    }

    protected void retrieveButtonNameFromCloud(final Button button) {
        // NJD TODO - we shoud get teh one with highest RSSI?
        Set<EddystoneBeacon> nearbyBeacons = beaconDao.getNearbyBeacons();
        if (!nearbyBeacons.isEmpty()) {

            // We use the unauthorized version so the user isn't challenged in any way: the user's google account
            // doesn't have to be declared.
            proximityBeaconHelper.retrieveAttachment((EddystoneBeacon) nearbyBeacons.toArray()[0], new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {

                @Override
                public void onFailure() {
                    Log.d("No description available for nearby beacon.");
                }

                @Override
                public void onSuccess(Optional<BeaconAttachment> beaconAttachment) {
                    if (beaconAttachment.isPresent()) {
                        String buttonDescription = beaconAttachment.get().getButtonDescription(button.getId());
                        Log.d("BeaconAttachment exists for nearby beacon ('" + button + "'), attachment is ('" + beaconAttachment + "')!");

                        button.setName(buttonDescription);
                        buttonDao.createOrUpdateButton(button);

                        updateButtonStateNotificationIfChanged(true);
                    } else {
                        Log.d("No BeaconAttachment exists for nearby beacon!");
                    }
                }
            });
        }
    }
}
