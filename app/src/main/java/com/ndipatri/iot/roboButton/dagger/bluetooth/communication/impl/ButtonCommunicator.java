package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl;

import android.bluetooth.BluetoothDevice;
import android.content.Context;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.BluetoothDisabledEvent;
import com.ndipatri.iot.roboButton.events.ButtonLostEvent;
import com.ndipatri.iot.roboButton.events.ButtonStateChangeRequest;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.events.StopAllButtonCommunicationsEvent;
import com.ndipatri.iot.roboButton.events.ToggleAllButtonsRequest;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.events.UserActivityEvent;
import com.ndipatri.iot.roboButton.models.BeaconAttachment;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.providers.eddystone.google.ProximityBeaconHelper;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.NotificationHelper;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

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
    protected abstract void requestRemoteDisable();
    protected abstract void requestRemoteEnable();
    protected abstract void startCommunicating();
    protected abstract void stopCommunicating();

    protected ButtonState lastNotifiedState;

    // This is for detecting the edge-case when you first move in and out of range..
    boolean isButtonInRange = false;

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

    protected String buttonId;

    protected BluetoothDevice bluetoothDevice;

    protected Context context;

    private BusProxy busProxy = new BusProxy();

    protected boolean started = false;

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

            started = true;
            startCommunicating();
        } else {
            bus.post(new BluetoothDisabledEvent());
            stop();
        }
    }

    protected void stop() {
        Log.d("stop()");

        if (started) {

            bus.post(new ButtonLostEvent(buttonId));

            notificationHelper.clearNotification(getButton().get());

            started = false;
            stopCommunicating();

            setLocalButtonState(ButtonState.OFFLINE);

            bus.unregister(busProxy);
        }
    }

    protected void setLocalButtonState(final ButtonState remoteState) {

        Log.d("setLocalButtonState(): " + remoteState);

        setButtonPersistedState(remoteState);

        bus.post(new ButtonUpdatedEvent(buttonId));

        updateButtonStateNotificationIfChanged();
    }

    protected void setButtonPersistedState(ButtonState buttonState) {
        Button button = getButton().get();
        button.setState(buttonState);
        buttonDao.createOrUpdateButton(button);
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().getAutoModeEnabled();
    }

    protected void onFirstSuccessfulCommunications() {
        if (RBApplication.getInstance().isScreenOn()) {
            Log.d("Enabling remote button");
            requestRemoteEnable();
        }
    }

    protected Optional<Button> getButton() {
        return buttonDao.getButton(buttonId);
    }

    private class BusProxy {

        @Subscribe
        public void onUserActivityEvent(UserActivityEvent userActivityEvent) {
            if (!RBApplication.getInstance().getProximalContextEnabled()) {
                if (RBApplication.getInstance().isScreenOn()) {
                    Log.d("Enabling remote button");
                    requestRemoteEnable();
                } else {
                    requestRemoteDisable();
                    Log.d("Disabling remote button");
                }
            }
        }

        @Subscribe
        public void onBeaconLost(final BeaconLostEvent event) {
            // See if we're still within a beacon distance threshold
            Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
            if (!closestBeaconOptional.isPresent()) {
                stop();
                notificationHelper.clearAllNotifications();
            }
        }

        @Subscribe
        public void onBeaconFound(final BeaconFoundEvent event) {
            Button button = getButton().get();

            if (button.getState().equals(ButtonState.CONNECTED_BUT_NO_DATA_YET)) {
                return;
            }

            // See if we're still within a beacon distance threshold
            Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
            if (closestBeaconOptional.isPresent()) {
                if (isButtonInRange) {
                    Log.d("Button is still in range.");

                } else {
                    Log.d("Button is now in range!");

                    if (isAutoModeEnabled() &&
                        button.isAutoModeEnabled() &&
                        ButtonState.OFF.equals(button.getState())) {

                        Log.d("Initiating Auto-On feature...");
                        requestRemoteStateChange(ButtonState.ON);
                    }
                }

                isButtonInRange = true;
            } else {
                notificationHelper.clearAllNotifications();

                if (!isButtonInRange) {
                    Log.d("Button is still out of range.");
                } else {
                    Log.d("Button is now out of range!");

                    if (isAutoModeEnabled() &&
                        button.isAutoModeEnabled() &&
                        ButtonState.ON.equals(button.getState())) {

                        Log.d("Initiating Auto-Off feature...");
                        requestRemoteStateChange(ButtonState.OFF);
                    }
                }

                isButtonInRange = false;
            }
        }

        @Subscribe
        public void onStopAllButtonCommunicationsEvent(final StopAllButtonCommunicationsEvent event) {
            stop();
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
        public void onUserMotionEvent(final UserActivityEvent event) {
            Log.d("onUserActivityEvent()");
            updateButtonStateNotificationIfChanged();
        }

        @Subscribe
        public void onApplicationFocusChanged(final ApplicationFocusChangeEvent event) {
            if (RBApplication.getInstance().isBackgrounded()) {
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

                Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                if (closestBeaconOptional.isPresent()) {
                    notificationHelper.sendNotification(closestBeaconOptional.get(), button);
                }
            }
        }
    }

    protected void retrieveButtonNameFromCloud(final Button button) {
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
        if (closestBeaconOptional.isPresent()) {

            final EddystoneBeacon closestBeacon = closestBeaconOptional.get();

            // We use the unauthorized version so the user isn't challenged in any way: the user's google account
            // doesn't have to be declared.
            proximityBeaconHelper.retrieveAttachment(closestBeacon, new ProximityBeaconHelper.ProximityBeaconCallback<Optional<BeaconAttachment>>() {

                @Override
                public void onAuthFailure() {
                    // This will only happen if attachment is corrupt.. so ignore this here.
                    Log.d("Authorization required but not available.");
                }

                @Override
                public void onFailure(Throwable t) {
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
