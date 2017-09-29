package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.support.v4.app.NotificationCompat;
import android.support.v4.app.NotificationManagerCompat;
import android.widget.RemoteViews;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.services.SystemStateService;

import java.util.Collection;

import io.realm.Realm;

/**
 * Responsible for displaying button notifications for nearby buttons when the
 * application is in the background.
 *
 * Notifications are only used when application is using 'Proximal Context'
 */
public class NotificationGenerator {

    private static RoboLogger Log = new RoboLogger(NotificationGenerator.class);

    private Context context;

    private ButtonDao buttonDao;

    private BeaconDiscoveryProvider beaconDiscoveryProvider;

    private static final int GEO_LOCATED_BEACON_SCAN_NOTIFICATION_ID = 998;
    private static final int EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID = 999;
    private static final String NOTIFICATION_CHANNEL_ID = "rbChannelId_01";
    private static final String NOTIFICATION_CHANNEL_NAME = "RoboButton Notification Channel";

    public NotificationGenerator(final Context context, final ButtonDao buttonDao, final BeaconDiscoveryProvider beaconDiscoveryProvider) {
        this.context = context;
        this.buttonDao = buttonDao;
        this.beaconDiscoveryProvider = beaconDiscoveryProvider;

        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);
    }

    public GeneratedNotification generateGeoFencingNotification() {
        return generateScanningNotification(R.string.scanning_for_nearby_fences);
    }

    public GeneratedNotification generateBeaconScanningNotification() {
        return generateScanningNotification(R.string.scanning_for_nearby_buttons);
    }

    private GeneratedNotification generateScanningNotification(int scanningTextResId) {

        String scanningString = context.getString(scanningTextResId);

        Log.d("Sending notification for scanning: '" + scanningString + "'.");

        // construct the Notification object.
        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(context);
        notificationBuilder.setWhen(System.currentTimeMillis());
        notificationBuilder.setSmallIcon(R.drawable.beacon_small);
        notificationBuilder.setAutoCancel(true);
        notificationBuilder.setGroup(RBApplication.getInstance().getPackageName());
        notificationBuilder.setOnlyAlertOnce(false);
        notificationBuilder.setPriority(Notification.PRIORITY_HIGH);

        notificationBuilder.setLights(0xFFff0000, 100, 100);

        joinNotificationChannel(notificationBuilder);

        Notification notification = notificationBuilder.build();

        RemoteViews contentView = new RemoteViews(context.getPackageName(), R.layout.notification);
        contentView.setImageViewResource(R.id.buttonImageView, R.drawable.beacon_small);
        contentView.setTextViewText(R.id.detailTextView, scanningString);
        notification.contentView = contentView;

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);

        return new GeneratedNotification(EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID, notification);
    }

    public GeneratedNotification generateButtonStateNotification(final Button button, final Integer notificationId) {

        Log.d("Sending notification for state '" + button.getState() + "'.");

        StringBuilder descSBuf = new StringBuilder("Nearby ");
        descSBuf.append(button.getName());
        if (button.getState().equals(ButtonState.disabled.name())) {
            descSBuf.append(" is disabled.");
        } else {
            descSBuf.append(" is ");
            descSBuf.append(button.isOff() ? "off." : "on.");
        }
        String buttonDescription = descSBuf.toString();

        StringBuilder actionSBuf = new StringBuilder("");
        if (button.getState().equals(ButtonState.disabled.name())) {
            actionSBuf.append("enable");
        } else {
            actionSBuf.append("Turn");
            actionSBuf.append(button.isOff() ? " on " : " off ");
        }
        String actionDescription = actionSBuf.toString();

        // construct the Notification object.
        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(context);
        notificationBuilder.setWhen(System.currentTimeMillis());
        notificationBuilder.setSmallIcon(ButtonState.valueOf(button.getState()).smallDrawableResourceId); // this is what shows up in notification bar before you pull it down
        notificationBuilder.setContentText(buttonDescription);
        notificationBuilder.setAutoCancel(true);
        notificationBuilder.setGroup(RBApplication.getInstance().getPackageName());
        notificationBuilder.setOnlyAlertOnce(true);
        notificationBuilder.setPriority(Notification.PRIORITY_HIGH);

        joinNotificationChannel(notificationBuilder);

        notificationBuilder.setVibrate(new long[]{0,     // start immediately
                200,   // on
                1000,  // off
                200,   // on
                -1});  // no repeat

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notificationId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        notificationBuilder.setContentIntent(launchPendingIntent);

        Intent toggleIntent = new Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION);
        toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.getId());
        PendingIntent togglePendingIntent = PendingIntent.getBroadcast(context, notificationId, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT);

        NotificationCompat.Action.Builder actionBuilder = new NotificationCompat.Action.Builder(android.R.drawable.ic_menu_call, actionDescription, togglePendingIntent);
        notificationBuilder.addAction(actionBuilder.build());

        RemoteViews contentView = new RemoteViews(context.getPackageName(), R.layout.notification);
        contentView.setImageViewResource(R.id.buttonImageView, ButtonState.valueOf(button.getState()).smallDrawableResourceId);
        contentView.setTextViewText(R.id.detailTextView, buttonDescription);
        notificationBuilder.setCustomContentView(contentView);

        return new GeneratedNotification(notificationId, notificationBuilder.build());
    }

    private void joinNotificationChannel(NotificationCompat.Builder notificationBuilder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(NOTIFICATION_CHANNEL_ID, NOTIFICATION_CHANNEL_NAME, NotificationManagerCompat.IMPORTANCE_LOW);
            channel.setSound(null, null);

            notificationBuilder.setChannelId(NOTIFICATION_CHANNEL_ID);
            ((NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE)).createNotificationChannel(channel);
        }
    }

    public static class GeneratedNotification {
        public Notification notification;
        public int notificationId;

        public GeneratedNotification(int notificationId, Notification notification) {
            this.notification = notification;
            this.notificationId = notificationId;
        }
    }
}
