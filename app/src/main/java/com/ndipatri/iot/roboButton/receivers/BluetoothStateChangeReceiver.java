package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.events.BluetoothStateChangeEvent;
import com.ndipatri.iot.roboButton.utils.BusProvider;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import javax.inject.Inject;

public class BluetoothStateChangeReceiver extends BroadcastReceiver {

    private static RoboLogger Log = new RoboLogger(BluetoothStateChangeReceiver.class);

    @Inject
    BusProvider bus;

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("onReceive()");

        ((RBApplication) context.getApplicationContext()).getGraph().inject(this);

        bus.post(new BluetoothStateChangeEvent());
    }
}
