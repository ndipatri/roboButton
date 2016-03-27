package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.utils.BusProvider;

import javax.inject.Inject;

public class ToggleReceiver extends BroadcastReceiver {

    public static final String TOGGLE_ACTION = "com.ndipatri.iot.roboButton.intent.action.TOGGLE";
    public static final String BUTTON_ID = "com.ndipatri.iot.roboButton.BUTTON_ID";

    private static final String TAG = ToggleReceiver.class.getCanonicalName();

    @Inject
    BusProvider bus;

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d(TAG, "onReceive()");

        ((RBApplication) context.getApplicationContext()).getGraph().inject(this);

        String buttonId = intent.getStringExtra(BUTTON_ID);
        Log.d(TAG, "Toggling.");

        bus.post(new ToggleButtonStateRequest(buttonId));
    }
}
