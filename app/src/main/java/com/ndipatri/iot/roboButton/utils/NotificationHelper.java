package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.util.Log;
import android.widget.RemoteViews;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.receivers.EnableReceiver;
import com.ndipatri.iot.roboButton.receivers.ToggleReceiver;

public class NotificationHelper {

    private static RoboLogger Log = new RoboLogger(NotificationHelper.class);

    private Context context;

    public NotificationHelper(Context context) {
        this.context = context;
    }

    public void clearAllNotifications() {
        Log.d("Clearing notification for all buttons.");
        NotificationManager notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.cancelAll();
    }

    public void clearNotification(Button button) {
        Log.d("Clearing notification for button '" + button.getName() + "'.");
        NotificationManager notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.cancel(button.getId().hashCode());
    }

    public void sendNotification(EddystoneBeacon eddystoneBeacon, Button button) {

        Log.d("Sending notification for state '" + button.getState() + "'.");

        StringBuilder sbuf = new StringBuilder("");

        if (button.getState().equals(ButtonState.disabled.name())) {
            sbuf.append(" enable ");
        } else {
            sbuf.append("Turn");
            sbuf.append(button.getState().equals(ButtonState.off.name()) ? " on " : " off ");
        }

        sbuf.append(button.getName()).append(" near ");
        sbuf.append(eddystoneBeacon.getDescription()).append(".");

        int notifId = button.getId().hashCode();

        NotificationManager notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);

        // construct the Notification object.
        Notification.Builder builder = new Notification.Builder(context);
        builder.setWhen(System.currentTimeMillis());
        builder.setSmallIcon(ButtonState.valueOf(button.getState()).smallDrawableResourceId); // this is what shows up in notification bar before you pull it down
        builder.setAutoCancel(true);
        builder.setOnlyAlertOnce(true);
        builder.setVibrate(new long[]{0,     // start immediately
                200,   // on
                1000,  // off
                200,   // on
                -1});  // no repeat

        Notification notification = builder.build();

        RemoteViews contentView = new RemoteViews(context.getPackageName(), R.layout.notification);
        contentView.setImageViewResource(R.id.buttonImageView, ButtonState.valueOf(button.getState()).smallDrawableResourceId);
        contentView.setTextViewText(R.id.detailTextView, sbuf.toString());
        notification.contentView = contentView;

        if (button.getState().equals(ButtonState.disabled.name())) {
            Intent enableIntent = new Intent(context, EnableReceiver.class);
            enableIntent.putExtra(EnableReceiver.BUTTON_ID, button.getId());
            enableIntent.setAction(EnableReceiver.ENABLE_ACTION);
            PendingIntent enablePendingIntent = PendingIntent.getBroadcast(context, notifId, enableIntent, PendingIntent.FLAG_CANCEL_CURRENT);

            contentView.setOnClickPendingIntent(R.id.detailTextView, enablePendingIntent);
        } else {
            Intent toggleIntent = new Intent(context, ToggleReceiver.class);
            toggleIntent.putExtra(ToggleReceiver.BUTTON_ID, button.getId());
            toggleIntent.setAction(ToggleReceiver.TOGGLE_ACTION);
            PendingIntent togglePendingIntent = PendingIntent.getBroadcast(context, notifId, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT);

            contentView.setOnClickPendingIntent(R.id.detailTextView, togglePendingIntent);
        }

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notifId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);


        notificationManager.notify(notifId, notification);
    }
}
