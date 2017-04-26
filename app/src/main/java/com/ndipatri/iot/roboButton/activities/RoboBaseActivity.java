package com.ndipatri.iot.roboButton.activities;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.support.v7.app.AppCompatActivity;
import android.widget.Toast;

import com.cantrowitz.rxbroadcast.RxBroadcast;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.fragments.EnableBluetoothDialogFragment;
import com.ndipatri.iot.roboButton.fragments.GrantFineLocationAccessDialogFragment;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import io.reactivex.disposables.Disposable;

public class RoboBaseActivity extends AppCompatActivity {

    private static RoboLogger Log = new RoboLogger(RoboBaseActivity.class);

    @Inject
    protected BluetoothProvider bluetoothProvider;

    protected EnableBluetoothDialogFragment enableBluetoothDialogFragment;
    protected GrantFineLocationAccessDialogFragment grantFineLocationAccessDialogFragment;

    private Disposable bluetoothStateChangeDisposable;
    private Disposable userRequestTimeoutDisposable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    protected void onResume() {
        super.onResume();

        beginUserPermissionCheck();
    }

    @Override
    protected void onPause() {
        super.onPause();

        if (null != bluetoothStateChangeDisposable) {
            bluetoothStateChangeDisposable.dispose();
        }

        if (null != userRequestTimeoutDisposable) {
            userRequestTimeoutDisposable.dispose();
        }
    }

    private Disposable registerForBluetoothStateChangeBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);

        return RxBroadcast.fromBroadcast(this, filter).subscribe(intent -> {
            if (null != enableBluetoothDialogFragment) {
                beginUserPermissionCheck();
            }
        });
    }

    private Disposable registerForUserRequestTimeoutBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(ParticleCloudHelper.USER_REQUEST_TIMEOUT);

        return RxBroadcast.fromLocalBroadcast(this, filter).subscribe(intent -> {
            Toast.makeText(RoboBaseActivity.this, "Request Failed.  Try again.", Toast.LENGTH_SHORT).show();
        });
    }

    private void beginUserPermissionCheck() {
        // NJD TODO - need to get this sorted for lower than M devices...
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (this.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
                grantFineLocationAccessDialogFragment = new GrantFineLocationAccessDialogFragment();
                grantFineLocationAccessDialogFragment.show(getSupportFragmentManager().beginTransaction(), "grant location access dialog");
            } else {
                continueWithUserPermissionCheck();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
                                           String permissions[],
                                           int[] grantResults) {
        switch ((short)requestCode) {
            case GrantFineLocationAccessDialogFragment.PERMISSION_REQUEST_FINE_LOCATION: {
                if (grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                    Log.d("coarse location permission granted");
                    continueWithUserPermissionCheck();
                } else {
                    Toast.makeText(this, "This application cannot run without Fine Location Access!", Toast.LENGTH_SHORT).show();
                    shutdownServices();
                }
                return;
            }
        }
    }

    private void continueWithUserPermissionCheck() {
        if (!bluetoothProvider.isBluetoothSupported()) {
            Toast.makeText(this, "This application cannot run without Bluetooth support!", Toast.LENGTH_SHORT).show();
            shutdownServices();
        } else {
            if (!bluetoothProvider.isBluetoothEnabled()) {
                enableBluetoothDialogFragment = new EnableBluetoothDialogFragment();
                enableBluetoothDialogFragment.show(getSupportFragmentManager().beginTransaction(), "enable bluetooth dialog");
            } else {
                finishUserPermissionCheck();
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
                    finishUserPermissionCheck();
                } else {
                    Toast.makeText(this, "This application cannot run without Bluetooth enabled!", Toast.LENGTH_SHORT).show();
                    shutdownServices();
                }
                break;
        }
    }

    private void shutdownServices() {
        stopSystemStateService();
        finish();
    }

    protected void finishUserPermissionCheck() {
        bluetoothStateChangeDisposable = registerForBluetoothStateChangeBroadcast();
        userRequestTimeoutDisposable = registerForUserRequestTimeoutBroadcast();

        startService(new Intent(this, SystemStateService.class));
    }

    protected void stopSystemStateService() {
        stopService(new Intent(this, SystemStateService.class));
    }

    protected boolean isProximalContextEnabled() {
        return RBApplication.getInstance().isProximalContextEnabled();
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().isAutoModeEnabled();
    }
}
