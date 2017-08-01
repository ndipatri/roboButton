package com.ndipatri.iot.roboButton.activities;

import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.widget.Toast;

import com.cantrowitz.rxbroadcast.RxBroadcast;
import com.ndipatri.iot.googleproximity.activities.RequirementsActivity;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.apis.particle.ParticleCloudHelper;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BluetoothProvider;
import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

import io.reactivex.disposables.Disposable;

public class RoboBaseActivity extends RequirementsActivity {

    private static RoboLogger Log = new RoboLogger(RoboBaseActivity.class);

    private Disposable userRequestTimeoutDisposable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        ((RBApplication) getApplicationContext()).getGraph().inject(this);
    }

    @Override
    protected void onPause() {
        super.onPause();

        if (null != userRequestTimeoutDisposable) {
            userRequestTimeoutDisposable.dispose();
        }
    }

    private Disposable registerForUserRequestTimeoutBroadcast() {
        IntentFilter filter = new IntentFilter();
        filter.addAction(ParticleCloudHelper.USER_REQUEST_TIMEOUT);

        return RxBroadcast.fromLocalBroadcast(this, filter).subscribe(intent -> {
            Toast.makeText(RoboBaseActivity.this, "Request Failed.  Try again.", Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    protected void failedToFulfillRequirements() {
        super.failedToFulfillRequirements();

        stopService(new Intent(this, SystemStateService.class));
    }

    @Override
    protected void successfullyFulfilledRequirements() {
        super.successfullyFulfilledRequirements();

        userRequestTimeoutDisposable = registerForUserRequestTimeoutBroadcast();

        startService(new Intent(this, SystemStateService.class));
    }

    protected boolean isProximalContextEnabled() {
        return RBApplication.getInstance().isProximalContextEnabled();
    }

    protected boolean isAutoModeEnabled() {
        return RBApplication.getInstance().isAutoModeEnabled();
    }
}
