package com.ndipatri.iot.roboButton.activities;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.events.BluetoothDisabledEvent;
import com.ndipatri.iot.roboButton.fragments.EnableBluetoothDialogFragment;
import com.ndipatri.iot.roboButton.services.MonitoringService;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

public class RoboBaseActivity extends Activity {

    private static RoboLogger Log = new RoboLogger(RoboBaseActivity.class);

    @Inject
    BusProvider bus;

    @Inject
    protected BluetoothProvider bluetoothProvider;

    protected EnableBluetoothDialogFragment enableBluetoothDialogFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    protected void onResume() {
        super.onResume();

        promptUserForBluetoothActivationIfNecessary();

        bus.register(ottoBusListener);
    }

    @Override
    protected void onPause() {
        super.onPause();

        bus.unregister(ottoBusListener);
    }

    // We do this because Otto doesn't dive down into base classes for the
    // @Subscribe annotation...
    private Object ottoBusListener = new Object() {

        @Subscribe
        public void onBluetoothDisabledEvent(BluetoothDisabledEvent bluetoothDisabledEvent) {
            Log.d("Bluetooth disabled!");

            if (null != enableBluetoothDialogFragment) {
                promptUserForBluetoothActivationIfNecessary();
            }
        }
    };

    protected void promptUserForBluetoothActivationIfNecessary() {

        if (!bluetoothProvider.isBluetoothSupported()) {
            Toast.makeText(this, "Bluetooth not supported on this device!", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            if (!bluetoothProvider.isBluetoothEnabled()) {
                enableBluetoothDialogFragment = new EnableBluetoothDialogFragment();
                enableBluetoothDialogFragment.show(getFragmentManager().beginTransaction(), "enable bluetooth dialog");
            } else {
                postBluetoothConfirmationSetup();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        switch (requestCode) {
            case EnableBluetoothDialogFragment.REQUEST_ENABLE_BT:
                enableBluetoothDialogFragment = null;

                if (resultCode == RESULT_OK) {
                    postBluetoothConfirmationSetup();
                } else {
                    Toast.makeText(this, "This application cannot run without Bluetooth uiClickable!", Toast.LENGTH_SHORT).show();
                    stopBluetoothMonitoringService();
                    finish();
                }
                break;
        }
    }

    protected void postBluetoothConfirmationSetup() {
        final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
        startService(buttonDiscoveryServiceIntent);
    }

    protected void stopBluetoothMonitoringService() {
        final Intent buttonDiscoveryServiceIntent = new Intent(this, MonitoringService.class);
        stopService(buttonDiscoveryServiceIntent);
    }
}
