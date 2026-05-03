package one.wzh.smswebhookrelay;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

public class RequestWorker extends Worker {

    public final static String DATA_URL = "URL";
    public final static String DATA_TEXT = "TEXT";
    public final static String DATA_HEADERS = "HEADERS";
    public final static String DATA_IGNORE_SSL = "IGNORE_SSL";
    public final static String DATA_MAX_RETRIES = "MAX_RETRIES";
    public final static String DATA_CHUNKED_MODE = "CHUNKED_MODE";

    public RequestWorker(
            @NonNull Context context,
            @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        Log.i("SmsWebhookRelay", "=== RequestWorker.doWork() STARTED ===");
        int maxRetries = getInputData().getInt(DATA_MAX_RETRIES, 10);

        if (getRunAttemptCount() > maxRetries) {
            Log.w("SmsWebhookRelay", "Request failed after " + getRunAttemptCount() + " attempts, giving up");
            return Result.failure();
        }

        String url = getInputData().getString(DATA_URL);
        String text = getInputData().getString(DATA_TEXT);
        String headers = getInputData().getString(DATA_HEADERS);
        boolean ignoreSsl = getInputData().getBoolean(DATA_IGNORE_SSL, false);
        boolean useChunkedMode = getInputData().getBoolean(DATA_CHUNKED_MODE, true);

        Log.d("SmsWebhookRelay", "Sending webhook to: " + url + " (attempt " + (getRunAttemptCount() + 1) + "/" + (maxRetries + 1) + ")");

        Request request = new Request(url, text);
        request.setJsonHeaders(headers);
        request.setIgnoreSsl(ignoreSsl);
        request.setUseChunkedMode(useChunkedMode);

        String result = request.execute();

        if (result.equals(Request.RESULT_RETRY)) {
            Log.w("SmsWebhookRelay", "Request to " + url + " failed, will retry (attempt " + (getRunAttemptCount() + 1) + "/" + (maxRetries + 1) + ")");
            return Result.retry();
        }

        if (result.equals(Request.RESULT_ERROR)) {
            Log.e("SmsWebhookRelay", "Request to " + url + " failed permanently (attempt " + (getRunAttemptCount() + 1) + "/" + (maxRetries + 1) + ")");
            return Result.failure();
        }

        Log.i("SmsWebhookRelay", "Request to " + url + " succeeded");
        return Result.success();
    }
}
