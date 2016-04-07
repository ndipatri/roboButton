package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl;

import android.content.Context;
import android.os.Handler;
import android.util.Log;

import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.punchthrough.bean.sdk.Bean;
import com.punchthrough.bean.sdk.BeanListener;
import com.punchthrough.bean.sdk.message.BeanError;
import com.punchthrough.bean.sdk.message.ScratchBank;

import java.io.UnsupportedEncodingException;


/**
 * Implementation of @see ButtonCommunicator that talks to the LightBlue device.
 */
public class LightBlueButtonCommunicatorImpl extends ButtonCommunicator {

    private static RoboLogger Log = new RoboLogger(LightBlueButtonCommunicatorImpl.class);

    private Bean discoveredBean;

    private static final int BEAN_STARTUP_DELAY = 10000;

    private int connectAttemptCount = 0;
    private static final int CONNECTION_ATTEMPT_LIMIT = 2;

    public LightBlueButtonCommunicatorImpl(final Context context, Bean discoveredBean) {
        super(context, discoveredBean.getDevice(), discoveredBean.getDevice().getAddress());

        Log.d("Starting LightBlue button communicator for '" + buttonId + "' (already connected).");

        this.discoveredBean = discoveredBean;

        start();
    }

    public void startCommunicating() {
        attemptButtonConnect();
        sendDelayedRemoteStateQuery();
    }

    public synchronized void attemptButtonConnect() {

        // try indefinitely until this communicator is explicitly running
        connectAttemptCount++;

        if (connectAttemptCount <= CONNECTION_ATTEMPT_LIMIT) {
            Log.d("attemptButtonConnect(): Attempt: '" + connectAttemptCount + "'.");
            discoveredBean.connect(context, getBeanConnectionListener());
        } else {
            Log.d("attemptButtonConnect(): Connection attempts expired.  Stopping.");
            connectAttemptCount = 0;
            stop();
        }
    }

    protected BeanListener getBeanConnectionListener() {
        return new BeanListener() {

            @Override
            public void onConnected() {
                Log.d("onConnected()");

                connectAttemptCount = 0;
                sendDelayedRemoteStateQuery();
            }

            @Override
            public void onConnectionFailed() {
                Log.d("onConnectionFailed()");

                attemptButtonConnect();
            }

            @Override
            public void onError(BeanError beanError) {
                Log.d("onError()");

                attemptButtonConnect();
            }

            @Override
            public void onDisconnected() {
                Log.d("onDisconnected()");

                stop();
            }

            @Override
            public void onSerialMessageReceived(byte[] bytes) {

                Log.d("onSerialMessageReceived()");

                if (state == STATE.RUNNING) {
                    ButtonState newButtonState;

                    String lightBlueButtonValue;
                    try {
                        lightBlueButtonValue = new String(bytes, "US-ASCII");
                    } catch (UnsupportedEncodingException e) {
                        lightBlueButtonValue = null;
                    }

                    if (lightBlueButtonValue != null) {

                        int buttonValue = lightBlueButtonValue.equals("unlocked") ? 0 : 1;

                        Log.d("Serial data from LightBlue Bean: '" + this + " ', '" + buttonValue + "'.");
                        try {
                            newButtonState = buttonValue > 0 ? ButtonState.ON : ButtonState.OFF;
                        } catch (NumberFormatException nex) {
                            newButtonState = null;
                        }

                        setLocalButtonState(newButtonState);
                    }
                }
            }

            @Override
            public void onScratchValueChanged(ScratchBank scratchBank, byte[] bytes) {
                Log.d("onScratchValueChanged()");
            }
        };
    }

    protected void setRemoteState(ButtonState buttonState) {
        if ((state == STATE.RUNNING || state == STATE.SHUTTING_DOWN) && discoveredBean != null && discoveredBean.isConnected()) {
            byte[] encodedButtonState = null;

            if (getButton().get().getState() != buttonState) {
                if (buttonState.value) {
                    encodedButtonState = new byte[]{'L', '1', '2', '3', '4'};
                    Log.d("Sending 'Lock' Command"); // GREEN
                } else {
                    encodedButtonState = new byte[]{'U', '1', '2', '3', '4'};
                    Log.d("Sending 'Unlock' Command"); // RED
                }
            }

            if (encodedButtonState != null) {
                discoveredBean.sendSerialMessage(encodedButtonState);
            }
        }
    }

    protected void sendDelayedRemoteStateQuery() {
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                sendRemoteStateQuery();
            }
        }, BEAN_STARTUP_DELAY);
    }

    protected void sendRemoteStateQuery() {
        if (state == STATE.RUNNING && discoveredBean != null && discoveredBean.isConnected()) {
            Log.d("Sending remote state query...");
            discoveredBean.sendSerialMessage(new byte[]{'Q', '1', '2', '3', '4'});
            // The LightBlue will respond with a serial message..
        }
    }

    protected void stop() {
        super.stop();

        disconnect();
        setLocalButtonState(ButtonState.OFFLINE);
    }

    protected void disconnect() {
        if (discoveredBean != null) {
            discoveredBean.disconnect();
        }
    }
}

