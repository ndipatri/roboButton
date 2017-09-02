package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.support.v4.app.NotificationCompat;
import android.widget.RemoteViews;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.providers.beacon.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.services.SystemStateService;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import io.realm.Realm;

/**
 * Responsible for displaying button notifications for nearby buttons when the
 * application is in the background.
 *
 * Notifications are only used when application is using 'Proximal Context'
 */
public class NotificationEngine {

    private static RoboLogger Log = new RoboLogger(NotificationEngine.class);

    private Context context;

    private Realm realm;

    private ButtonDao buttonDao;

    private BeaconDiscoveryProvider beaconDiscoveryProvider;

    private Set<Integer> existingNotifications = new TreeSet<>();

    private NotificationManager notificationManager;

    public NotificationEngine(final Context context, final ButtonDao buttonDao, final BeaconDiscoveryProvider beaconDiscoveryProvider) {
        this.context = context;
        this.buttonDao = buttonDao;
        this.beaconDiscoveryProvider = beaconDiscoveryProvider;

        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);
    }

    public void start() {
        realm = Realm.getDefaultInstance();

        notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);
    }

    public void stop() {
        realm.close();
    }

    public void updateNotifications() {

        Log.d("Updating notifications...");
        if (RBApplication.getInstance().isInBackground() && RBApplication.getInstance().isProximalContextEnabled()) {

            // Remember previous notifications
            Set<Integer> previousNotifications = new TreeSet<>(existingNotifications);
            existingNotifications.clear();

            // Determine current notifications due to nearby buttons ...
            Collection<Button> nearbyButtons = buttonDao.getAllNearbyButtons(realm);
            Log.d("Nearby buttons(" + nearbyButtons + ").");
            for (Button nearbyButton : nearbyButtons) {
                int notificationId = sendButtonStateNotification(nearbyButton);
                existingNotifications.add(notificationId);
                Log.d("Notifying for button (" + notificationId + ") ...");
            }

            if (existingNotifications.isEmpty()) {
                // Determine current notifications due to beacon scanning ...
                if (beaconDiscoveryProvider.isScanning()) {
                    // NJD TODO - this will make people hate me
                    //ToneHelper.playTone(TONE_DTMF_0, 250);
                    int notificationId = sendBeaconScanningNotification();
                    existingNotifications.add(notificationId);
                    Log.d("Notifying for beacon scanning (" + notificationId + ") ...");
                }
            }

            // Remove expired notifications.
            previousNotifications.removeAll(existingNotifications);
            for (Integer expiredNotificationId : previousNotifications) {
                Log.d("Removing notification for button (" + expiredNotificationId + ") ...");
                notificationManager.cancel(expiredNotificationId);
            }
        } else {
            Log.d("Clearing notification for all buttons.");
            notificationManager.cancelAll();
            existingNotifications.clear();
        }
    }

    private Integer sendBeaconScanningNotification() {
        Log.d("Sending notification for beacon scanning.");

        int notificationId = 999; // hard coded for beacon scanning notification

        // construct the Notification object.
        Notification.Builder builder = new Notification.Builder(context);
        builder.setWhen(System.currentTimeMillis());
        builder.setSmallIcon(R.drawable.beacon_small);
        builder.setAutoCancel(true);
        builder.setGroup(RBApplication.getInstance().getPackageName());
        builder.setOnlyAlertOnce(false);

        builder.setLights(0xFFff0000, 100, 100);

        Notification notification = builder.build();

        RemoteViews contentView = new RemoteViews(context.getPackageName(), R.layout.notification);
        contentView.setImageViewResource(R.id.buttonImageView, R.drawable.beacon_small);
        contentView.setTextViewText(R.id.detailTextView, context.getString(R.string.scanning_for_nearby_buttons));
        notification.contentView = contentView;

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notificationId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);

        notificationManager.notify(notificationId, notification);

        return notificationId;

    }

    private Integer sendButtonStateNotification(final Button button) {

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

        int notificationId = button.getId().hashCode();

        // construct the Notification object.
        NotificationCompat.Builder notificationBuilder = new NotificationCompat.Builder(context);
        notificationBuilder.setWhen(System.currentTimeMillis());
        notificationBuilder.setSmallIcon(ButtonState.valueOf(button.getState()).smallDrawableResourceId); // this is what shows up in notification bar before you pull it down
        notificationBuilder.setContentText(buttonDescription);
        notificationBuilder.setAutoCancel(true);
        notificationBuilder.setGroup(RBApplication.getInstance().getPackageName());
        notificationBuilder.setOnlyAlertOnce(true);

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

        Notification notification = notificationBuilder.build();

        notificationManager.notify(notificationId, notification);

        return notificationId;
    }
}
