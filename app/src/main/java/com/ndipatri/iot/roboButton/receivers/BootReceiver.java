package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.services.MonitoringService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class BootReceiver extends BroadcastReceiver {

    private static RoboLogger Log = new RoboLogger(BootReceiver.class);

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("Starting MonitoringService ...");
        context.startService(new Intent(context, MonitoringService.class));
    }
}
