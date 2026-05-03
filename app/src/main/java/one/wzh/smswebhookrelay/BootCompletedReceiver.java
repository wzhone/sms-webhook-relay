package one.wzh.smswebhookrelay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.core.content.ContextCompat;

public class BootCompletedReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent != null ? intent.getAction() : null;
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action) &&
                !Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            return;
        }

        try {
            /*
             * Best-effort fallback for devices that allow autostart. Some Android
             * versions and OEM ROMs may reject foreground-service starts from boot;
             * SMS forwarding still works after the user opens the app once.
             */
            Intent serviceIntent = new Intent(context, SmsForwardingForegroundService.class);
            ContextCompat.startForegroundService(context, serviceIntent);
        } catch (RuntimeException e) {
            Log.w("SmsWebhookRelay", "Could not start foreground service after boot: " + e.getMessage());
        }
    }
}
