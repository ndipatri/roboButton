package com.ndipatri.iot.roboButton.utils;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import com.ndipatri.iot.roboButton.R;
import com.ndipatri.iot.roboButton.RBApplication;
import com.ndipatri.iot.roboButton.activities.MainActivity;
import com.ndipatri.iot.roboButton.dagger.bluetooth.discovery.interfaces.BeaconDiscoveryProvider;
import com.ndipatri.iot.roboButton.dagger.daos.ButtonDao;
import com.ndipatri.iot.roboButton.enums.ButtonState;
import com.ndipatri.iot.roboButton.models.Button;
import com.ndipatri.iot.roboButton.services.SystemStateService;

import java.util.Collection;
import java.util.Set;
import java.util.TreeSet;

import io.reactivex.disposables.Disposable;
import io.realm.Realm;
import io.realm.RealmResults;

import static android.media.ToneGenerator.TONE_DTMF_0;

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

    private ApplicationWatcher applicationWatcher;

    // This is a 'live' Realm object.  As such, it should not be modified
    // only observed.
    private RealmResults<Button> nearbyButtons;

    private Set<Integer> existingNotifications = new TreeSet<>();

    private NotificationManager notificationManager;

    private Disposable proximalContextChangedDisposable;
    private Disposable applicationStateChangeDisposable;
    private Disposable beaconDiscoveryDisposable;

    public NotificationEngine(final Context context, final ApplicationWatcher applicationWatcher, final ButtonDao buttonDao, final BeaconDiscoveryProvider beaconDiscoveryProvider) {
        this.context = context;
        this.applicationWatcher = applicationWatcher;
        this.buttonDao = buttonDao;
        this.beaconDiscoveryProvider = beaconDiscoveryProvider;

        ((RBApplication) RBApplication.getInstance().getApplicationContext()).getGraph().inject(this);
    }

    public void start() {
        realm = Realm.getDefaultInstance();

        notificationManager = (NotificationManager) RBApplication.getInstance().getSystemService(Context.NOTIFICATION_SERVICE);

        nearbyButtons = buttonDao.getAllNearbyButtons(realm);
        nearbyButtons.addChangeListener(element -> NotificationEngine.this.updateNotifications());

        updateNotifications();

        proximalContextChangedDisposable = registerForProximalContextChanged();
        applicationStateChangeDisposable = registerForApplicationStateChanged();
        beaconDiscoveryDisposable = registerForBeaconDiscoveryStateChanged();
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

    private Disposable registerForBeaconDiscoveryStateChanged() {
        return beaconDiscoveryProvider.getBeaconDiscoveryStateChange().subscribe(applicationState -> {
            updateNotifications();
        });
    }

    public void stop() {
        nearbyButtons.removeAllChangeListeners();
        nearbyButtons = null;
        realm.close();

        if (null != proximalContextChangedDisposable) {
            proximalContextChangedDisposable.dispose();
        }

        if (null != applicationStateChangeDisposable) {
            applicationStateChangeDisposable.dispose();
        }

        if (null != beaconDiscoveryDisposable) {
            beaconDiscoveryDisposable.dispose();
        }
    }

    private void updateNotifications() {

        Log.d("Updating notifications...");
        if (RBApplication.getInstance().isInBackground() && RBApplication.getInstance().isProximalContextEnabled()) {

            // Remember previous notifications
            Set<Integer> previousNotifications = new TreeSet<>(existingNotifications);
            existingNotifications.clear();

            // Determine current notifications due to nearby buttons ...
            Collection<Button> nearbyButtons = buttonDao.getAllNearbyButtons(realm);
            for (Button nearbyButton : nearbyButtons) {
                int notificationId = sendButtonStateNotification(nearbyButton);
                existingNotifications.add(notificationId);
                Log.d("Notifying for button (" + notificationId + ") ...");
            }

            // Determine current notifications due to beacon scanning ...
            if (beaconDiscoveryProvider.isScanning()) {
                ToneHelper.playTone(TONE_DTMF_0, 250);
                int notificationId = sendBeaconScanningNotification();
                existingNotifications.add(notificationId);
                Log.d("Notifying for beacon scanning (" + notificationId + ") ...");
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
        builder.setSmallIcon(R.drawable.blue_button_small);
        builder.setAutoCancel(true);
        builder.setGroup(RBApplication.getInstance().getPackageName());
        builder.setOnlyAlertOnce(false);

        builder.setLights(0xFFff0000, 100, 100);

        builder.setVibrate(new long[]{0,     // start immediately
                1000,   // on
                2000,  // off
                1000,   // on
                3});  // no repeat

        Notification notification = builder.build();

        RemoteViews contentView = new RemoteViews(context.getPackageName(), R.layout.notification);
        contentView.setImageViewResource(R.id.buttonImageView, R.drawable.blue_button_small);
        contentView.setTextViewText(R.id.detailTextView, "Scanning for nearby buttons!");
        notification.contentView = contentView;

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notificationId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);

        notificationManager.notify(notificationId, notification);

        return notificationId;

    }

    private Integer sendButtonStateNotification(final Button button) {

        Log.d("Sending notification for state '" + button.getState() + "'.");

        StringBuilder sbuf = new StringBuilder("");

        if (button.getState().equals(ButtonState.disabled.name())) {
            sbuf.append(" enable ");
        } else {
            sbuf.append("Turn");
            sbuf.append(button.isOff() ? " on " : " off ");
        }

        sbuf.append(button.getName()).append(" near ");
        sbuf.append(button.getAssociatedBeacon().getDescription()).append(".");

        int notificationId = button.getId().hashCode();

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
        PendingIntent togglePendingIntent = PendingIntent.getBroadcast(context, notificationId, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT);

        contentView.setOnClickPendingIntent(R.id.detailTextView, togglePendingIntent);

        Intent activityIntent = new Intent(context, MainActivity.class);
        PendingIntent launchPendingIntent = PendingIntent.getActivity(context, notificationId, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT);
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent);

        notificationManager.notify(notificationId, notification);

        return notificationId;
    }
}
