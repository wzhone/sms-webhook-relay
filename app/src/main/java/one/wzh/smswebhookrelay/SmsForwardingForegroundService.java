package one.wzh.smswebhookrelay;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class SmsForwardingForegroundService extends Service {

    public static final String ACTION_INCREMENT_FORWARDED_COUNT =
            "one.wzh.smswebhookrelay.action.INCREMENT_FORWARDED_COUNT";

    private static final String CHANNEL_ID = "SmsForwarding";
    private static final int NOTIFICATION_ID = 1;

    private int forwardedCount = 0;
    private String serviceStartedAt;

    @Override
    public void onCreate() {
        super.onCreate();
        serviceStartedAt = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.getDefault())
                .format(new Date());
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_INCREMENT_FORWARDED_COUNT.equals(intent.getAction())) {
            forwardedCount++;
        }

        Notification notification = buildNotification();

        /*
         * This foreground service is intentionally only a reliability anchor.
         * SMS delivery still enters through the manifest SmsBroadcastReceiver so
         * one incoming message is not processed by two receiver registrations.
         */
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        return START_STICKY;
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private void createNotificationChannel() {
        NotificationManager notificationManager = getSystemService(NotificationManager.class);
        if (notificationManager == null) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                getString(R.string.foreground_service_channel),
                NotificationManager.IMPORTANCE_LOW
        );
        channel.setDescription(getString(R.string.foreground_service_channel_description));
        notificationManager.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String countText = getString(R.string.foreground_service_text, forwardedCount);
        String startedAtText = getString(R.string.foreground_service_started_at, serviceStartedAt);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.foreground_service_title))
                .setContentText(countText)
                .setStyle(new Notification.BigTextStyle()
                        .bigText(countText + "\n" + startedAtText))
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .setShowWhen(false)
                .build();
    }
}
