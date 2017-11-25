package com.ndipatri.iot.roboButton.utils

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.support.v4.app.NotificationCompat
import android.widget.RemoteViews
import com.ndipatri.iot.roboButton.R
import com.ndipatri.iot.roboButton.RBApplication
import com.ndipatri.iot.roboButton.activities.MainActivity
import com.ndipatri.iot.roboButton.enums.ButtonState
import com.ndipatri.iot.roboButton.models.Button
import com.ndipatri.iot.roboButton.services.SystemStateService

class NotificationGenerator(private val context: Context) {

    init {
        (RBApplication.getInstance().applicationContext as RBApplication).graph.inject(this)
    }

    data class GeneratedNotification (var notificationId: Int, var notification: Notification)

    fun generateButtonStateNotification(button: Button, notificationId: Int?): GeneratedNotification {

        Log.d("Sending notification for state '" + button.state + "'.")

        val descSBuf = StringBuilder("Nearby ")
        descSBuf.append(button.name)
        if (button.state == ButtonState.disabled.name) {
            descSBuf.append(" is disabled.")
        } else {
            descSBuf.append(" is ")
            descSBuf.append(if (button.isOff) "off." else "on.")
        }
        val buttonDescription = descSBuf.toString()

        val actionSBuf = StringBuilder("")
        if (button.state == ButtonState.disabled.name) {
            actionSBuf.append("enable")
        } else {
            actionSBuf.append("Turn")
            actionSBuf.append(if (button.isOff) " on " else " off ")
        }
        val actionDescription = actionSBuf.toString()

        // construct the Notification object.
        val notificationBuilder = NotificationCompat.Builder(context, createChannelNotification()!!)
        notificationBuilder.setWhen(System.currentTimeMillis())
        notificationBuilder.setSmallIcon(ButtonState.valueOf(button.state).smallDrawableResourceId) // this is what shows up in notification bar before you pull it down
        notificationBuilder.setContentText(buttonDescription)
        notificationBuilder.setAutoCancel(true)
        notificationBuilder.setGroup(RBApplication.getInstance().packageName)
        notificationBuilder.setOnlyAlertOnce(true)
        notificationBuilder.priority = NotificationCompat.PRIORITY_DEFAULT

        notificationBuilder.setVibrate(longArrayOf(0, // start immediately
                200, // on
                1000, // off
                200, // on
                -1))  // no repeat

        val activityIntent = Intent(context, MainActivity::class.java)
        val launchPendingIntent = PendingIntent.getActivity(context, notificationId!!, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT)
        notificationBuilder.setContentIntent(launchPendingIntent)

        val toggleIntent = Intent(SystemStateService.BUTTON_TOGGLE_INTENT_ACTION)
        toggleIntent.putExtra(SystemStateService.BUTTON_ID, button.id)
        val togglePendingIntent = PendingIntent.getBroadcast(context, notificationId, toggleIntent, PendingIntent.FLAG_CANCEL_CURRENT)

        val actionBuilder = NotificationCompat.Action.Builder(android.R.drawable.ic_menu_call, actionDescription, togglePendingIntent)
        notificationBuilder.addAction(actionBuilder.build())

        val contentView = RemoteViews(context.packageName, R.layout.notification)
        contentView.setImageViewResource(R.id.buttonImageView, ButtonState.valueOf(button.state).smallDrawableResourceId)
        contentView.setTextViewText(R.id.detailTextView, buttonDescription)
        notificationBuilder.setCustomContentView(contentView)

        return GeneratedNotification(notificationId, notificationBuilder.build())
    }

    fun generateScanningNotification(scanningTextResId: Int): GeneratedNotification {

        val scanningString = context.getString(scanningTextResId)

        Log.d("Sending notification for scanning: '$scanningString'.")

        // construct the Notification object.
        val notificationBuilder = NotificationCompat.Builder(context, createChannelNotification()!!)
        notificationBuilder.setWhen(System.currentTimeMillis())
        notificationBuilder.setSmallIcon(R.drawable.beacon_small)
        notificationBuilder.setAutoCancel(true)
        notificationBuilder.setGroup(RBApplication.getInstance().packageName)
        notificationBuilder.setOnlyAlertOnce(false)
        notificationBuilder.priority = NotificationCompat.PRIORITY_DEFAULT

        notificationBuilder.setLights(-0x10000, 100, 100)

        val contentView = RemoteViews(context.packageName, R.layout.notification)
        contentView.setImageViewResource(R.id.buttonImageView, R.drawable.beacon_small)
        contentView.setTextViewText(R.id.detailTextView, scanningString)
        notificationBuilder.setCustomContentView(contentView)

        val notification = notificationBuilder.build()

        val activityIntent = Intent(context, MainActivity::class.java)
        val launchPendingIntent = PendingIntent.getActivity(context, EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID, activityIntent, PendingIntent.FLAG_CANCEL_CURRENT)
        contentView.setOnClickPendingIntent(R.id.buttonImageView, launchPendingIntent)

        return GeneratedNotification(EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID, notification)
    }

    /**
     * Idempotent.  Only creates channel if it doesn't already exist.
     *
     * @return The generated channel notification or NULL if channels not supported.
     */
    private fun createChannelNotification(): String? {
        var joinedChannelId: String? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            val serviceObject = context.getSystemService(Context.NOTIFICATION_SERVICE)
            if (null != serviceObject) {
                val notificationManager = serviceObject as NotificationManager

                if (null == notificationManager.getNotificationChannel(NOTIFICATION_CHANNEL_ID)) {

                    val channel = NotificationChannel(NOTIFICATION_CHANNEL_ID, NOTIFICATION_CHANNEL_NAME, NotificationManager.IMPORTANCE_MIN)
                    serviceObject.createNotificationChannel(channel)
                }

                joinedChannelId = NOTIFICATION_CHANNEL_ID
            }
        }

        return joinedChannelId
    }

    companion object {

        private val Log = RoboLogger(NotificationGenerator::class.java)

        private val EDDYSTONE_BEACON_SCAN_NOTIFICATION_ID = 999
        private val NOTIFICATION_CHANNEL_NAME = "RoboButton Notification Channel"
        private val NOTIFICATION_CHANNEL_ID = "rbChannelId_01"
    }
}
