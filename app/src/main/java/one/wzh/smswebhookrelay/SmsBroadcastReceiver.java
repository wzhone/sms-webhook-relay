package one.wzh.smswebhookrelay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.telephony.SmsMessage;

import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.WorkRequest;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public class SmsBroadcastReceiver extends BroadcastReceiver {

    private Context context;

    @Override
    public void onReceive(Context context, Intent intent) {
        this.context = context;
        android.util.Log.i("SmsWebhookRelay", "SMS broadcast received, processing...");

        Bundle bundle = intent.getExtras();
        if (bundle == null) {
            return;
        }

        Object[] pdus = (Object[]) bundle.get("pdus");
        if (pdus == null || pdus.length == 0) {
            return;
        }

        StringBuilder content = new StringBuilder();
        final SmsMessage[] messages = new SmsMessage[pdus.length];
        String format = bundle.getString("format");
        for (int i = 0; i < pdus.length; i++) {
            messages[i] = SmsMessage.createFromPdu((byte[]) pdus[i], format);
            content.append(messages[i].getDisplayMessageBody());
        }

        ArrayList<ForwardingConfig> configs = ForwardingConfig.getAll(context);
        String sender = messages[0].getOriginatingAddress();
        if (sender == null) {
            return;
        }

        for (ForwardingConfig config : configs) {
            if (!matchesSender(sender, config.getSender())) {
                continue;
            }

            if (!config.getIsSmsEnabled()) {
                continue;
            }

            int slotId = this.detectSim(bundle) + 1;
            String slotValue = "undetected";
            if (slotId < 0) {
                slotId = 0;
            }

            if (config.getSimSlot() > 0 && config.getSimSlot() != slotId) {
                continue;
            }

            if (slotId > 0) {
                slotValue = String.valueOf(slotId);
            }

            android.util.Log.i("SmsWebhookRelay", "Triggering webhook for SMS from: " + sender + " on slot: " + slotValue);
            this.callWebHook(config, sender, slotValue, content.toString());
        }
    }

    protected void callWebHook(ForwardingConfig config, String sender, String slotValue,
                               String content) {

        String message = config.prepareMessage(sender, content, slotValue);

        /*
         * Do not require WorkManager's network constraint here. Some OEM Android
         * builds report connectivity unreliably for background jobs; attempting
         * the request immediately and relying on retry backoff is more robust.
         */
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                .build();
        
        android.util.Log.i("SmsWebhookRelay", "Creating WorkManager request with flexible network constraints");

        Data data = new Data.Builder()
                .putString(RequestWorker.DATA_URL, config.getUrl())
                .putString(RequestWorker.DATA_TEXT, message)
                .putString(RequestWorker.DATA_HEADERS, config.getHeaders())
                .putBoolean(RequestWorker.DATA_IGNORE_SSL, config.getIgnoreSsl())
                .putBoolean(RequestWorker.DATA_CHUNKED_MODE, config.getChunkedMode())
                .putInt(RequestWorker.DATA_MAX_RETRIES, config.getRetriesNumber())
                .build();

        WorkRequest workRequest =
                new OneTimeWorkRequest.Builder(RequestWorker.class)
                        .setConstraints(constraints)
                        .setBackoffCriteria(
                                BackoffPolicy.EXPONENTIAL,
                                OneTimeWorkRequest.MIN_BACKOFF_MILLIS,
                                TimeUnit.MILLISECONDS
                        )
                        .setInputData(data)
                        .build();

        android.util.Log.i("SmsWebhookRelay", "Enqueuing WorkManager request for URL: " + config.getUrl());
        
        WorkManager
                .getInstance(this.context)
                .enqueue(workRequest);
                
        android.util.Log.i("SmsWebhookRelay", "WorkManager request enqueued successfully");
        this.incrementForwardedCount();

    }

    protected boolean matchesSender(String smsSender, String configuredSender) {
        String asterisk = ForwardingConfig.getDefaultSender();
        if (asterisk.equals(configuredSender)) {
            return true;
        }

        /*
         * Sender matching is a simple contains search. Android may expose the
         * sender as a phone number, short code, or alphanumeric sender ID; this
         * keeps the rule easy to understand across all of those formats.
         */
        if (smsSender == null || configuredSender == null || configuredSender.isEmpty()) {
            return false;
        }
        return smsSender.toLowerCase(Locale.ROOT).contains(configuredSender.toLowerCase(Locale.ROOT));
    }

    private void incrementForwardedCount() {
        Intent intent = new Intent(this.context, SmsForwardingForegroundService.class);
        intent.setAction(SmsForwardingForegroundService.ACTION_INCREMENT_FORWARDED_COUNT);
        /*
         * The notification count is intentionally process-local. It reflects the
         * current foreground-service lifetime, not a persisted delivery metric.
         */
        androidx.core.content.ContextCompat.startForegroundService(this.context, intent);
    }

    private int detectSim(Bundle bundle) {
        int slotId = -1;
        Set<String> keySet = bundle.keySet();
        for (String key : keySet) {
            switch (key) {
                case "phone":
                    slotId = bundle.getInt("phone", -1);
                    break;
                case "slot":
                    slotId = bundle.getInt("slot", -1);
                    break;
                case "simId":
                    slotId = bundle.getInt("simId", -1);
                    break;
                case "simSlot":
                    slotId = bundle.getInt("simSlot", -1);
                    break;
                case "slot_id":
                    slotId = bundle.getInt("slot_id", -1);
                    break;
                case "simnum":
                    slotId = bundle.getInt("simnum", -1);
                    break;
                case "slotId":
                    slotId = bundle.getInt("slotId", -1);
                    break;
                case "slotIdx":
                    slotId = bundle.getInt("slotIdx", -1);
                    break;
                case "android.telephony.extra.SLOT_INDEX":
                    slotId = bundle.getInt("android.telephony.extra.SLOT_INDEX", -1);
                    break;
                default:
                    if (key.toLowerCase().contains("slot") | key.toLowerCase().contains("sim")) {
                        String value = bundle.getString(key, "-1");
                        if (value.equals("0") | value.equals("1") | value.equals("2")) {
                            slotId = bundle.getInt(key, -1);
                        }
                    }
            }

            if (slotId != -1) {
                break;
            }
        }

        return slotId;
    }
}
