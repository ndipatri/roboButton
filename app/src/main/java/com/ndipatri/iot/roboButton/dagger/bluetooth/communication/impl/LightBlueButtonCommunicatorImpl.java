package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl;

import android.content.Context;
import android.os.Handler;

import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.punchthrough.bean.sdk.Bean;
import com.punchthrough.bean.sdk.BeanListener;
import com.punchthrough.bean.sdk.message.BeanError;
import com.punchthrough.bean.sdk.message.Callback;
import com.punchthrough.bean.sdk.message.ScratchBank;
import com.punchthrough.bean.sdk.message.SketchMetadata;

import java.io.UnsupportedEncodingException;


/**
 * Implementation of @see ButtonCommunicator that talks to the LightBlue device.
 */
public class LightBlueButtonCommunicatorImpl extends ButtonCommunicator {

    private static RoboLogger Log = new RoboLogger(LightBlueButtonCommunicatorImpl.class);

    private Bean discoveredBean;

    private static final String BUTTON_SKETCH_NAME = "robo";

    private static final int BEAN_STARTUP_DELAY = 10000;

    public LightBlueButtonCommunicatorImpl(final Context context, Bean discoveredBean) {
        super(context, discoveredBean.getDevice(), discoveredBean.getDevice().getAddress());

        Log.d("Starting LightBlue button communicator for '" + buttonId + "' (already connected).");

        this.discoveredBean = discoveredBean;

        start();
    }

    public void startCommunicating() {

        // There's no explicit re-try logic on connecting.. If the bean fails to connect,
        // the beanConnectionListener() will be notified and we will stop this communicator;
        // with the hope that another will be spawn shortly thereafter...
        discoveredBean.connect(context, getBeanConnectionListener());
    }

    protected BeanListener getBeanConnectionListener() {
        return new BeanListener() {

            @Override
            public void onConnected() {
                Log.d("onConnected");
                discoveredBean.readSketchMetadata(new Callback<SketchMetadata>() {
                    @Override
                    public void onResult(SketchMetadata sketchMetaData) {
                        String sketchName = sketchMetaData.hexName();

                        if (!sketchName.contains(BUTTON_SKETCH_NAME)) {
                            // We're talking to a LightBlue Bean that is NOT
                            // running our sketch! it's a trap! </endAckbarVoice>
                            stop();
                            return;
                        }
                    }
                });

                setLocalButtonState(ButtonState.CONNECTED_BUT_NO_DATA_YET);

                sendDelayedRemoteStateQuery();
            }

            @Override
            public void onConnectionFailed() {
                Log.d("onConnectionFailed()");

                stop();
            }

            @Override
            public void onError(BeanError beanError) {
                Log.d("onError()");

                stop();
            }

            @Override
            public void onReadRemoteRssi(int i) {
                Log.d("onReadRemoteRssi(): '" + i + "'.");

            }

            @Override
            public void onDisconnected() {
                Log.d("onDisconnected()");

                stop();
            }

            @Override
            public void onSerialMessageReceived(byte[] bytes) {

                Log.d("onSerialMessageReceived()");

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

            @Override
            public void onScratchValueChanged(ScratchBank scratchBank, byte[] bytes) {
                Log.d("onScratchValueChanged()");
            }
        };
    }

    protected void requestRemoteStateChange(ButtonState buttonState) {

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
            try {
                discoveredBean.sendSerialMessage(encodedButtonState);
            } catch (Exception ex) {
                // This is a low level attempt, so we don't attempt
                // to modify local state at all due to this error..
                Log.e("Exception while communicating with button.", ex);
            }
        }
    }

    protected void requestRemoteDisable() {
        try {
            Log.d("Sending remote disable...");
            discoveredBean.sendSerialMessage(new byte[] {'D', '1', '2', '3', '4'});
        } catch (Exception ex) {
            // This is a low level attempt, so we don't attempt
            // to modify local state at all due to this error..
            Log.e("Exception while trying to remote disable button.", ex);
        }
    }

    protected void requestRemoteEnable() {
        try {
            Log.d("Sending remote enable...");
            discoveredBean.sendSerialMessage(new byte[] {'E', '1', '2', '3', '4'});
        } catch (Exception ex) {
            // This is a low level attempt, so we don't attempt
            // to modify local state at all due to this error..
            Log.e("Exception while trying to remote enable button.", ex);
        }
    }

    protected void sendDelayedRemoteStateQuery() {
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                Log.d("Sending remote state query...");

                Button button = getButton().get();

                if (button.getState().isCommunicating) {
                    discoveredBean.sendSerialMessage(new byte[]{'Q', '1', '2', '3', '4'});
                    // The LightBlue will respond with a serial message..
                }
            }
        }, BEAN_STARTUP_DELAY);
    }

    @Override
    protected void stopCommunicating() {
        disconnect();
    }

    protected void disconnect() {
        if (discoveredBean != null) {
            discoveredBean.disconnect();
        }
    }
}

