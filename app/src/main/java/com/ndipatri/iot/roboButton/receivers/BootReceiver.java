package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.ndipatri.iot.roboButton.services.SystemStateService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

import static com.ndipatri.iot.roboButton.services.SystemStateService.MONITOR_GEOFENCE_ACTION;

public class BootReceiver extends BroadcastReceiver {

    private static RoboLogger Log = new RoboLogger(BootReceiver.class);

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("Starting MonitoringService ...");

        Intent serviceIntent = new Intent(context, SystemStateService.class);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            // The understanding is that this service will soon promote itself to foreground
            context.startService(serviceIntent);
        }
    }
}
