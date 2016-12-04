package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.widget.RemoteViews;

import com.google.common.base.Optional;
import com.google.common.collect.HashMultimap;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.apis.eddystone.google.models.Beacon;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.events.ApplicationFocusChangeEvent;
import com.ndipatri.iot.roboButton.events.BeaconFoundEvent;
import com.ndipatri.iot.roboButton.events.BeaconLostEvent;
import com.ndipatri.iot.roboButton.events.ProximalContextModeChange;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.receivers.EnableReceiver;
import com.ndipatri.iot.roboButton.receivers.ToggleReceiver;
import com.squareup.otto.Subscribe;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import javax.inject.Inject;

import io.realm.Realm;
import io.realm.RealmChangeListener;
import io.realm.RealmResults;

/**
 * Responsible for displaying button notifications for nearby buttons when the
 * application is in the background.
 *
 * Notifications are only used when application is using 'Proximal Context'
 */
public class NotificationEngine {

    private static RoboLogger Log = new RoboLogger(NotificationEngine.class);

    private Context context;
    private BusProvider bus;

    private Realm realm;

    // During this time, we ignore all but the last notification request for a particular
    // Button.
    private long NOTIFICATION_DEBOUNCE_PERIOD = 3000;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private RealmResults<Button> relevantButtons;

    // We need to keep track of closest beacon.  We need to know when this
    // changes...
    EddystoneBeacon currentClosestBeacon = null;

    // We need to 'debounce' notifications for any single Button to avoid chatter.
    Map<Button, Runnable> pendingNotifications = new HashMap<>();

    @Inject
    BeaconDao beaconDao;

    private Handler mainThreadHandler;

    public NotificationEngine(Context context, BusProvider bus) {
        this.context = context;
        this.bus = bus;

        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);

        // A new handler using the Looper associated with UI Thread.
        mainThreadHandler = new Handler();
    }

    public void start() {
        bus.register(this);
        realm = Realm.getDefaultInstance();

        updateRelevantList();
    }

    public void stop() {
        relevantButtons = null;
        realm.close();
        bus.unregister(this);
    }

    private void updateRelevantList() {
        relevantButtons = Button.getAllRelevantButtons(realm, beaconDao);

        if (null != relevantButtons) {
            relevantButtons.addChangeListener(element -> updateNotifications());
        }

        updateNotifications();
    }

    @Subscribe
    public void onBeaconFoundEvent(BeaconFoundEvent beaconFoundEvent) {
        processBeaconUpdate();
    }

    @Subscribe
    public void onBeaconLost(BeaconLostEvent beaconLostEvent) {
        processBeaconUpdate();
    }

    private void processBeaconUpdate() {
        Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
        if (closestBeaconOptional.isPresent()) {

            EddystoneBeacon newClosestBeacon = closestBeaconOptional.get();

            if (null == currentClosestBeacon || !newClosestBeacon.equals(currentClosestBeacon)) {
                updateRelevantList();
                currentClosestBeacon = newClosestBeacon;
            }
         } else {
            currentClosestBeacon = null;
        }
    }

    @Subscribe
    public void onApplicationFocusChangeEvent(ApplicationFocusChangeEvent event) {
        updateNotifications();
    }

    @Subscribe
    public void onProximalContextModeChange(ProximalContextModeChange proximalContextModeChange) {
        updateNotifications();
    }

    private void updateNotifications() {

        clearAllNotifications();

        if (RBApplication.getInstance().isInBackground()) {
            Collection<Button> relevantButtons = Button.getAllRelevantButtons(realm, beaconDao);

            if (null != relevantButtons) {
                Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeaconWithinItsOwnThreshold();
                for (Button relevantButton : relevantButtons) {

                    Runnable existingButtonNotifcation = pendingNotifications.get(relevantButton);
                    if (null != existingButtonNotifcation) {
                        mainThreadHandler.removeCallbacks(existingButtonNotifcation);
                    }

                    // Queue up notification for this button
                    pendingNotifications.put(relevantButton, getNotificationRunnable(closestBeaconOptional.get(), relevantButton));
                    mainThreadHandler.postDelayed(pendingNotifications.get(relevantButton), NOTIFICATION_DEBOUNCE_PERIOD);
                }
            }
        }
    }

    public void clearAllNotifications() {
        Log.d("Clearing notification for all buttons.");
        NotificationManager notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.cancelAll();
    }

    public Runnable getNotificationRunnable(final EddystoneBeacon eddystoneBeacon, final Button button) {

        return () -> {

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
            builder.setGroup(RBApplication.getInstance().getPackageName());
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

            pendingNotifications.remove(this);
        };
    }
}
