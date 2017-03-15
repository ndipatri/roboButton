package com.ndipatri.iot.roboButton.activities;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.support.v4.app.FragmentActivity;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.widget.Toast;

import com.cantrowitz.rxbroadcast.RxBroadcast;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.fragments.EnableBluetoothDialogFragment;
import com.ndipatri.iot.roboButton.fragments.GrantFineLocationAccessDialogFragment;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import io.reactivex.disposables.Disposable;

public class RoboBaseActivity extends FragmentActivity {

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

        promptUserForBluetoothActivationIfNecessary();
        promptUserForLocationPermissionIfNecessary();

        bluetoothStateChangeDisposable = registerForBluetoothStateChangeBroadcast();
        userRequestTimeoutDisposable = registerForUserRequestTimeoutBroadcast();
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

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        // Inflate the menu items for use in the action bar
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu_main_activity, menu);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {

        MenuItem toggleAutoControlMenuItem = menu.findItem(R.id.toggle_auto_control);
        int autoControlStringResource = isAutoModeEnabled() ? R.string.disable_auto_control : R.string.enable_auto_control;
        toggleAutoControlMenuItem.setTitle(autoControlStringResource);

        MenuItem toggleProximalContextMenuItem = menu.findItem(R.id.toggle_proximal_context);
        int proximalContexStringResource = isProximalContextEnabled() ? R.string.disable_proximal_context : R.string.enable_proximal_context;
        toggleProximalContextMenuItem.setTitle(proximalContexStringResource);

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        // Handle presses on the action bar items
        switch (item.getItemId()) {
            case R.id.view_nearby_beacons:

                startActivity(new Intent(this, ViewNearbyBeaconsActivity.class));

                return true;

            case R.id.toggle_auto_control:

                RBApplication.getInstance().setAutoModeEnabled(!isAutoModeEnabled());

                return true;

            case R.id.toggle_proximal_context:

                RBApplication.getInstance().setProximalContextEnabled(!isProximalContextEnabled());

                return true;

            default:
                return super.onOptionsItemSelected(item);
        }
    }

    private Disposable registerForBluetoothStateChangeBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);

        return RxBroadcast.fromBroadcast(this, filter).subscribe(intent -> {
            if (null != enableBluetoothDialogFragment) {
                promptUserForBluetoothActivationIfNecessary();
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

    protected boolean isProximalContextEnabled() {
        return RBApplication.getInstance().isProximalContextEnabled();
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().isAutoModeEnabled();
    }
}
