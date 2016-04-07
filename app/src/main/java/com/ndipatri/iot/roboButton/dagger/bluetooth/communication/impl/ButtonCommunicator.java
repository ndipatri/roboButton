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
 * class will call the implementation of the 'setRemoteState' method which will, presumably, send a new state quest to the
 * connected button.
 *
 */
public abstract class ButtonCommunicator {

    private static RoboLogger Log = new RoboLogger(ButtonCommunicator.class);

    protected abstract void setRemoteState(ButtonState buttonState);
    protected abstract void startCommunicating();

    protected enum STATE {
        RUNNING,
        SHUTTING_DOWN,
        STOPPED,;
    }

    protected STATE state = STATE.STOPPED;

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

                        sendButtonStateNotificationIfChanged(true);
                    } else {
                        Log.d("No BeaconAttachment exists for nearby beacon!");
                    }
                }
            });
        }
    }

    protected Button createOrUpdateButton(final String buttonAddress) {

        Button discoveredButton;

        Optional<Button> persistedButton = getButton();

        if (persistedButton.isPresent()) {
            discoveredButton = persistedButton.get();
        } else {
            discoveredButton = new Button(buttonAddress, buttonAddress, true);
        }
        discoveredButton.setState(ButtonState.OFFLINE);

        buttonDao.createOrUpdateButton(discoveredButton);

        return discoveredButton;
    }

    protected void start() {

        bus.register(busProxy);

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            state = STATE.RUNNING;

            setButtonPersistedState(ButtonState.OFFLINE);
            sendButtonStateNotificationIfChanged();

            registerForScreenWakeBroadcast();
            startCommunicating();
        } else {
            bus.post(new BluetoothDisabledEvent());
            state = STATE.STOPPED;
        }
    }

    public void shutdown() {
        if (state != STATE.RUNNING) {
            return;
        }

        Button button = getButton().get();

        if (isAutoModeEnabled() && button.isAutoModeEnabled()) {
            if (state == STATE.RUNNING) {
                state = STATE.SHUTTING_DOWN;
                if (button.getState() != ButtonState.OFF) {
                    Log.d("Auto Shutdown!");
                    setRemoteState(ButtonState.OFF);
                }
            }
        }

        new Handler(context.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                stop();
            }
        }, 2000);
    }

    protected void stop() {
        Log.d("stop()");

        if (state == STATE.STOPPED) {
            return;
        }

        if (state == STATE.RUNNING) {
            unRegisterForScreenWakeBroadcast();
        }
        state = STATE.STOPPED;

        postButtonLostEvent(buttonId);

        notificationHelper.clearNotification(getButton().get());

        setLocalButtonState(ButtonState.OFFLINE);

        new Handler(context.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                bus.unregister(busProxy);
            }
        });
    }

    protected void setLocalButtonState(final ButtonState remoteState) {

        Log.d("setLocalButtonState(): " + remoteState);

        setAutoOnIfApplicable(remoteState);
        setButtonPersistedState(remoteState);
        sendButtonStateNotificationIfChanged();
    }

    private void setAutoOnIfApplicable(final ButtonState remoteState) {

        Button button = getButton().get();

        if (state == STATE.RUNNING &&
            button.getState() == ButtonState.OFFLINE &&
            isAutoModeEnabled() &&
            button.isAutoModeEnabled() &&
            remoteState == ButtonState.OFF) {

            // Now that we've established we can communicate with newly discovered
            // button, let's set its auto-state....
            setRemoteState(ButtonState.ON);
        }
    }

    protected void setButtonPersistedState(ButtonState buttonState) {
        Button button = getButton().get();
        button.setState(buttonState);
        buttonDao.createOrUpdateButton(button);

        if (state == STATE.RUNNING) {
            postButtonUpdatedEvent(buttonId);
        }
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

    public Optional<Button> getButton() {
        return buttonDao.getButton(buttonId);
    }

    private class BusProxy {

        @Subscribe
        public void onBeaconLost(final BeaconLostEvent event) {
            // See if all beacons have been lost...
            Set<EddystoneBeacon> beacons = beaconDao.getNearbyBeacons();
            if (beacons.isEmpty()) {
                shutdown();
                notificationHelper.clearAllNotifications();
            }
        }

        @Subscribe
        public void onMonitoringServiceDestroyedEvent(final MonitoringServiceDestroyedEvent event) {
            shutdown();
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
                setRemoteState(event.requestedButtonState);
            }
        }

        @Subscribe
        public void onApplicationFocusChanged(final ApplicationFocusChangeEvent event) {
            if (event.inBackground) {
                sendButtonStateNotificationIfChanged(true);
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

        setRemoteState(requestedButtonState);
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
            sendButtonStateNotificationIfChanged();
        }
    };

    protected void sendButtonStateNotificationIfChanged() {
        sendButtonStateNotificationIfChanged(false);
    }

    protected void sendButtonStateNotificationIfChanged(boolean force) {

        Button button = getButton().get();

        if (RBApplication.getInstance().isBackgrounded() &&
                (force || lastNotifiedState == null || button.getState() != lastNotifiedState)) {
            lastNotifiedState = button.getState();
            notificationHelper.sendNotification(button);
        }
    }
}
