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
        Log.d("onReceive()");
        final Intent monitoringServiceIntent = new Intent(context, MonitoringService.class);
        monitoringServiceIntent.putExtra(RBApplication.SHOULD_SCAN_FOR_BEACON_PARM, true);

        context.startService(monitoringServiceIntent);
    }
}
