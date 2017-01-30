package com.ndipatri.iot.roboButton.activities;

import android.Manifest;
import android.app.Activity;
import android.app.Fragment;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.support.v4.app.FragmentActivity;
import android.widget.Toast;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.events.UserRequestTimeoutEvent;
import com.ndipatri.iot.roboButton.fragments.EnableBluetoothDialogFragment;
import com.ndipatri.iot.roboButton.fragments.GrantFineLocationAccessDialogFragment;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;
import com.squareup.otto.Subscribe;

import javax.inject.Inject;

public class RoboBaseActivity extends FragmentActivity {

    private static RoboLogger Log = new RoboLogger(RoboBaseActivity.class);

    @Inject
    BusProvider bus;

    @Inject
    protected BluetoothProvider bluetoothProvider;

    protected EnableBluetoothDialogFragment enableBluetoothDialogFragment;
    protected GrantFineLocationAccessDialogFragment grantFineLocationAccessDialogFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);

        bus.register(ottoBusListener);
    }

    @Override
    protected void onResume() {
        super.onResume();

        promptUserForBluetoothActivationIfNecessary();
        promptUserForLocationPermissionIfNecessary();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();

        bus.unregister(ottoBusListener);
    }

    // We do this because Otto doesn't dive down into base classes for the
    // @Subscribe annotation...
    private Object ottoBusListener = new Object() {

        @Subscribe
        public void onBluetoothStateChangeEvent(BluetoothStateChangeEvent event) {
            if (null != enableBluetoothDialogFragment) {
                promptUserForBluetoothActivationIfNecessary();
            }
        }

        @Subscribe
        public void onUserRequestTimeoutEvent(UserRequestTimeoutEvent event) {
            Toast.makeText(RoboBaseActivity.this, "Request Failed.  Try again.", Toast.LENGTH_SHORT).show();
        }
    };

    protected void promptUserForBluetoothActivationIfNecessary() {

        if (!bluetoothProvider.isBluetoothSupported()) {
            Toast.makeText(this, "Bluetooth not supported on this device!", Toast.LENGTH_SHORT).show();
            finish();
        } else {
            if (!bluetoothProvider.isBluetoothEnabled()) {
                enableBluetoothDialogFragment = new EnableBluetoothDialogFragment();
                enableBluetoothDialogFragment.show(getSupportFragmentManager().beginTransaction(), "enable bluetooth dialog");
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
                    Toast.makeText(this, "This application cannot run without Bluetooth enabled!", Toast.LENGTH_SHORT).show();
                    stopBluetoothMonitoringService();
                    finish();
                }
                break;
        }
    }

    private void promptUserForLocationPermissionIfNecessary() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (this.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                grantFineLocationAccessDialogFragment = new GrantFineLocationAccessDialogFragment();
                grantFineLocationAccessDialogFragment.show(getSupportFragmentManager().beginTransaction(), "grant location access dialog");
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String permissions[],
                                           int[] grantResults) {
        switch (requestCode) {
            case GrantFineLocationAccessDialogFragment.PERMISSION_REQUEST_COARSE_LOCATION: {
                if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d("coarse location permission granted");
                    postBluetoothConfirmationSetup();
                } else {
                    Toast.makeText(this, "This application cannot run without Fine Location Access!", Toast.LENGTH_SHORT).show();
                    stopBluetoothMonitoringService();
                    finish();
                }
                return;
            }
        }
    }

    protected void postBluetoothConfirmationSetup() {
        startService(new Intent(this, SystemStateService.class));
    }

    protected void stopBluetoothMonitoringService() {
        final Intent buttonDiscoveryServiceIntent = new Intent(this, SystemStateService.class);
        stopService(buttonDiscoveryServiceIntent);
    }


}
