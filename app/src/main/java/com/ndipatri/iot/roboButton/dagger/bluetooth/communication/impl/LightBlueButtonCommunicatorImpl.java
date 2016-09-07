package com.ndipatri.iot.roboButton.dagger.bluetooth.communication.impl;

import android.content.Context;
import android.os.Handler;

import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ButtonUpdatedEvent;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.punchthrough.bean.sdk.Bean;
import com.punchthrough.bean.sdk.BeanListener;
import com.punchthrough.bean.sdk.message.BeanError;
import com.punchthrough.bean.sdk.message.Callback;
import com.punchthrough.bean.sdk.message.ScratchBank;
import com.punchthrough.bean.sdk.message.ScratchData;
import com.punchthrough.bean.sdk.message.SketchMetadata;

import java.io.UnsupportedEncodingException;


/**
 * Implementation of @see ButtonCommunicator that talks to the LightBlue device.
 */
public class LightBlueButtonCommunicatorImpl extends ButtonCommunicator {

    private static RoboLogger Log = new RoboLogger(LightBlueButtonCommunicatorImpl.class);

    private Bean discoveredBean;

    private static final String BUTTON_SKETCH_NAME = "robo";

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

                        Log.d("readSketchMetadata.onResult(): '" + sketchName + "'.");

                        if (!sketchName.contains(BUTTON_SKETCH_NAME)) {
                            // We're talking to a LightBlue Bean that is NOT
                            // running our sketch! it's a trap! </endAckbarVoice>
                            Log.d("connected to non-roboButton bean. disconnecting!");
                            stop();
                            return;
                        }
                    }
                });

                setLocalButtonState(ButtonState.CONNECTED_BUT_NO_DATA_YET);
                sendRemoteStateQuery();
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

                try {
                    String incomingSerialMessage = new String(bytes, "US-ASCII");
                    Log.d("serial message payload: (" + incomingSerialMessage + "')");
                } catch (UnsupportedEncodingException e) {
                    Log.e("couldn't decode incoming serial message.");
                }
            }

            @Override
            public void onScratchValueChanged(ScratchBank scratchBank, byte[] scratchBytes) {
                Log.d("onScratchValueChanged()");
                if (scratchBank == ScratchBank.BANK_4) { // switchState
                    processIncomingSwitchStateScratchData(scratchBytes);
                }
                if (scratchBank == ScratchBank.BANK_3) { // enabledState
                    processIncomingEnabledStateScratchData(scratchBytes);
                }
            }
        };
    }

    protected void requestRemoteStateChange(ButtonState buttonState) {

        byte[] encodedButtonState = null;

        if (getButton().get().getState() != buttonState) {
            if (buttonState.value) {
                encodedButtonState = new byte[]{1};
                Log.d("Sending 'Lock' Command"); // GREEN
            } else {
                encodedButtonState = new byte[]{0};
                Log.d("Sending 'Unlock' Command"); // RED
            }
        }

        if (encodedButtonState != null) {
            try {
                discoveredBean.setScratchData(ScratchBank.BANK_4, encodedButtonState);
            } catch (Exception ex) {
                // This is a low level attempt, so we don't attempt
                // to modify local state at all due to this error..
                Log.e("Exception while communicating with button.", ex);
            }
        }
    }

    @Override
    protected void requestRemoteEnable(boolean enabled) {
        try {
            Log.d("Sending remote enable (" + enabled + ")...");
            if (discoveredBean.isConnected()) {

                byte enabledByte = (byte) (enabled ? 0x01 : 0x00);

                discoveredBean.setScratchData(ScratchBank.BANK_3, new byte[]{enabledByte});
            }
        } catch (Exception ex) {
            // This is a low level attempt, so we don't attempt
            // to modify local state at all due to this error..
            Log.e("Exception while trying to remote enable button.", ex);
        }
    }

    protected void sendRemoteStateQuery() {
        Log.d("Sending RemoteState Query...");
        discoveredBean.readScratchData(ScratchBank.BANK_4, new Callback<ScratchData>() {
            @Override
            public void onResult(ScratchData scratchData) {
                Log.d("Incoming SwitchState query response!");
                if (null != scratchData) {
                    Log.d("Query result scratch data. ('" + scratchData + "').");
                    processIncomingSwitchStateScratchData(scratchData.data());
                }
            }
        });

        discoveredBean.readScratchData(ScratchBank.BANK_3, new Callback<ScratchData>() {
            @Override
            public void onResult(ScratchData scratchData) {
                Log.d("Incoming EnableState query response!");
                if (null != scratchData) {
                    Log.d("Query result scratch data. ('" + scratchData + "').");
                    processIncomingEnabledStateScratchData(scratchData.data());
                }
            }
        });
    }

    protected void processIncomingSwitchStateScratchData(byte[] scratchBytes) {
        Log.d("Processing incoming SwitchState scratch data ...");

        if (getButton().get().getState() == ButtonState.DISABLED) {
            Log.d("Button is disabled so ignoring incoming state change.");
            return;
        }

        if (scratchBytes.length > 0) {
            int remoteStateValue = scratchBytes[0];
            setLocalButtonState(remoteStateValue > 0 ? ButtonState.ON : ButtonState.OFF);
        } else {
            Log.d("empty!");
        }
    }

    protected void processIncomingEnabledStateScratchData(byte[] scratchBytes) {
        Log.d("Processing incoming EnabledState scratch data ...");
        if (scratchBytes.length > 0) {
            int remoteEnabledValue = scratchBytes[0];

            // By convention, we know the RoboButton was just enabled, it's state is OFF
            // initially.
            setLocalButtonState(remoteEnabledValue > 0 ? ButtonState.OFF : ButtonState.DISABLED);
        } else {
            Log.d("empty!");
        }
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

