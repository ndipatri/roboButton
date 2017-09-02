package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

public class BootReceiver extends BroadcastReceiver {

    private static RoboLogger Log = new RoboLogger(BootReceiver.class);

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("Starting MonitoringService ...");

        // The idea here is we start our service in the foreground and if we quickly
        // stop if we're found not to be in a geoFence...
        context.startService(new Intent(context, SystemStateService.class));
    }
}
