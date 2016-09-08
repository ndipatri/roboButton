package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.events.ButtonEnabledStateRequest;
import com.ndipatri.iot.roboButton.events.ToggleButtonStateRequest;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

public class EnableReceiver extends BroadcastReceiver {

    public static final String ENABLE_ACTION = "com.ndipatri.iot.roboButton.intent.action.ENABLE";
    public static final String BUTTON_ID = "com.ndipatri.iot.roboButton.BUTTON_ID";

    private static RoboLogger Log = new RoboLogger(EnableReceiver.class);

    @Inject
    BusProvider bus;

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("onReceive()");

        ((RBApplication) context.getApplicationContext()).getGraph().inject(this);

        String buttonId = intent.getStringExtra(BUTTON_ID);
        Log.d("Enabling.");

        bus.post(new ButtonEnabledStateRequest(buttonId, true));
    }
}
