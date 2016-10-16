package com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces;

import android.content.Context;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

/**
 * This class will begin scanning for buttons if at least one nearby beacon is found.
 *
 * This class will stop scanning for buttons if the last nearby beacon is lost.
 *
 * Implementations of this class will handle starting and stopping button discovery
 * (@see _startButtonDiscovery() and @see _stopButtonDiscovery())
 *
 * Implementations of this class are also responsible for spawning their own ButtonCommunicator; this
 * abstract class is only concerned with button discovery.
 */
public abstract class ButtonDiscoveryProvider {

    private static RoboLogger Log = new RoboLogger(ButtonDiscoveryProvider.class);

    protected boolean discovering = false;

    @Inject
    protected BluetoothProvider bluetoothProvider;

    @Inject
    protected BusProvider bus;

    protected Context context;

    protected abstract void _startButtonDiscovery();
    protected abstract void _stopButtonDiscovery();

    public ButtonDiscoveryProvider(Context context) {
        this.context = context;

        RBApplication.getInstance().getGraph().inject(this);
    }

    /**
     * Derived classes should call this
     * @param discoveredButton
     */
    protected void onButtonDiscovered(Button discoveredButton) {

    }

    public void startButtonDiscovery() {

        if (discovering) {
            // make this request idempotent
            return;
        }
        this.discovering = true;

        Log.d("Starting button discovery...");

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            _startButtonDiscovery();
        } else {
            discovering = false;
        }
    }

    public void stopButtonDiscovery() {
        this.discovering = false;

        if (bluetoothProvider.isBluetoothSupported() && bluetoothProvider.isBluetoothEnabled()) {
            _stopButtonDiscovery();
        }
    }
}
