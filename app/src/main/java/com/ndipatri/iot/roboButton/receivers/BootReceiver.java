package com.ndipatri.iot.roboButton.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.services.MonitoringService;
import com.ndipatri.iot.roboButton.utils.RoboLogger;

/**
 * Created by ndipatri on 2/6/15.
 */
public class BootReceiver extends BroadcastReceiver {

    private static RoboLogger Log = new RoboLogger(BootReceiver.class);

    @Override
    public void onReceive(Context context, Intent intent) {
        Log.d("onReceive()");
        final Intent buttonDiscoveryServiceIntent = new Intent(context, MonitoringService.class);
        buttonDiscoveryServiceIntent.putExtra(RBApplication.USER_IS_STILL, true);
        context.startService(buttonDiscoveryServiceIntent);
    }
}
