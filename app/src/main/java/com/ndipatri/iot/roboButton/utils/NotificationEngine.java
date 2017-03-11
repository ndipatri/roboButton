package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.widget.RemoteViews;

import com.google.common.base.Optional;
import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.dagger.daos.BeaconDao;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.models.EddystoneBeacon;
import com.ndipatri.iot.roboButton.services.SystemStateService;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import io.reactivex.disposables.Disposable;
import io.realm.Realm;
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

    private Realm realm;

    private ButtonDao buttonDao;
    private BeaconDao beaconDao;

    private ApplicationWatcher applicationWatcher;

    // During this time, we ignore all but the last notification request for a particular
    // Button.
    private long NOTIFICATION_DEBOUNCE_PERIOD = 3000;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private RealmResults<Button> liveNearbyButtons;

    // This is a 'live' Realm object.
    private EddystoneBeacon liveClosestBeacon;

    // We need to 'debounce' notifications for any single Button to avoid chatter.
    Map<Button, Runnable> pendingNotifications = new HashMap<>();

    private Handler mainThreadHandler;

    private Disposable proximalContextChangedDisposable;
    private Disposable applicationStateChangeDisposable;

    public NotificationEngine(final Context context, final ApplicationWatcher applicationWatcher, final ButtonDao buttonDao, final BeaconDao beaconDao) {
        this.context = context;
        this.applicationWatcher = applicationWatcher;
        this.buttonDao = buttonDao;
        this.beaconDao = beaconDao;

        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);

        // A new handler using the Looper associated with UI Thread.
        mainThreadHandler = new Handler();
    }

    public void start() {
        realm = Realm.getDefaultInstance();

        liveNearbyButtons = buttonDao.getAllNearbyButtons(realm);
        liveNearbyButtons.addChangeListener(element -> NotificationEngine.this.updateNotifications());

        updateNotifications();

        proximalContextChangedDisposable = registerForProximalContextChanged();
        applicationStateChangeDisposable = registerForApplicationStateChanged();
    }

    private Disposable registerForProximalContextChanged() {
        return RBApplication.getInstance().getProximalContextEnabled().asObservable().subscribe(proximalContextEnabled -> {
            updateNotifications();
        });
    }

    private Disposable registerForApplicationStateChanged() {
        return applicationWatcher.getAppState().subscribe(applicationState -> {
            updateNotifications();
        });
    }

    public void stop() {
        liveNearbyButtons = null;
        realm.close();

        if (null != proximalContextChangedDisposable) {
            proximalContextChangedDisposable.dispose();
        }

        if (null != applicationStateChangeDisposable) {
            applicationStateChangeDisposable.dispose();
        }
    }

    private void updateNotifications() {

        clearAllNotifications();

        if (RBApplication.getInstance().isInBackground() && RBApplication.getInstance().isProximalContextEnabled()) {
            Collection<Button> relevantButtons = buttonDao.getAllRelevantButtons(realm);

            if (null != relevantButtons) {
                Optional<EddystoneBeacon> closestBeaconOptional = beaconDao.getClosestBeacon(realm);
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

    private void clearAllNotifications() {
        Log.d("Clearing notification for all buttons.");
        NotificationManager notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);
        notificationManager.cancelAll();
    }

    private Runnable getNotificationRunnable(final EddystoneBeacon eddystoneBeacon, final Button button) {

        return () -> {

            Log.d("Sending notification for state '" + button.getState() + "'.");

            StringBuilder sbuf = new StringBuilder("");

            if (button.getState().equals(ButtonState.disabled.name())) {
                sbuf.append(" enable ");
            } else {
                sbuf.append("Turn");
                sbuf.append(button.isOff() ? " on " : " off ");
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

            Intent toggleIntent = new Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION);
            toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.getId());
            PendingIntent togglePendingIntent = PendingIntent.getBroadcast(context, notifId, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT);

            contentView.setOnClickPendingIntent(R.id.detailTextView, togglePendingIntent);

            Intent activityIntent = new Intent(context, MainActivity.class);
            PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notifId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
            contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);

            notificationManager.notify(notifId, notification);

            pendingNotifications.remove(this);
        };
    }
}
