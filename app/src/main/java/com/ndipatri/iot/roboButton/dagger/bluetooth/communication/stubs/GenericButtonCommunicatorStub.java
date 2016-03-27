package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.stubs;

import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.os.Handler;

import com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl.ButtonCommunicator;
import com.ndipatri.iot.roboButton.enums.ButtonState;

import java.util.HashMap;

public class GenericButtonCommunicatorStub extends ButtonCommunicator {

    protected long STUB_DELAY_MILLIS = 1000;

    // This is our fake remote button's state.. This needs to persist across various instances
    // of communicator (as we go in and out of eddystoneBeacon)
    //
    // We maintain a separate notion of the remote button state as synchronizing this and 'localButtonState'
    // is the main job of a ButtonCommunicator.
    private static HashMap<String, ButtonState> remoteButtonStates = new HashMap<>();

    private ButtonState getRemoteButtonState() {
        ButtonState localButtonState = remoteButtonStates.get(buttonId);
        if (localButtonState == null) {
            localButtonState = ButtonState.OFF;
            remoteButtonStates.put(buttonId, localButtonState);
        }

        return localButtonState;
    }

    private void setRemoteButtonState(ButtonState buttonState) {
        remoteButtonStates.put(buttonId, buttonState);
    }

    public GenericButtonCommunicatorStub(final Context context, final BluetoothDevice device, final String buttonId) {
        super(context, device, buttonId);
        start();
    }

    @Override
    public void startCommunicating() {
        // Here we assume we've communicated with remote button and determined its current state, without changing it.
        setLocalButtonState(getRemoteButtonState());
    }

    // We will assume this is always successful with a slight delay..
    protected void setRemoteState(final ButtonState requestedButtonState) {

        setRemoteButtonState(requestedButtonState);

        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                if (state == STATE.RUNNING) {
                    if (requestedButtonState.value) {
                        setLocalButtonState(ButtonState.ON);
                    } else {
                        setLocalButtonState(ButtonState.OFF);
                    }
                }
            }
        }, STUB_DELAY_MILLIS);
    }
}

