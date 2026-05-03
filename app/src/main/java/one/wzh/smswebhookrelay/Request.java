package one.wzh.smswebhookrelay;

import android.annotation.SuppressLint;
import android.util.Log;

import org.apache.http.conn.ssl.AllowAllHostnameVerifier;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.util.Iterator;

import javax.net.ssl.HttpsURLConnection;

import one.wzh.smswebhookrelay.SSLSocketFactory.TLSSocketFactory;

public class Request {

    private final String payload;
    private boolean ignoreSsl = false;
    private boolean useChunkedMode = true;
    private String error = null;

    private HttpURLConnection connection;

    public static final String RESULT_SUCCESS = "success";
    public static final String RESULT_ERROR = "error";
    public static final String RESULT_RETRY = "error_retry";

    public Request(String urlString, String payload) {
        this.payload = payload;

        URL url;
        try {
            url = new URL(urlString);
        } catch (MalformedURLException e) {
            Log.e("SmsWebhookRelay", "malformed url error: " + urlString);
            this.error = RESULT_ERROR;
            return;
        }

        try {
            this.connection = (HttpURLConnection) url.openConnection();
        } catch (IOException e) {
            Log.e("SmsWebhookRelay", "open connection error: " + e);
            this.error = RESULT_ERROR;
            return;
        }

        try {
            this.connection.setRequestMethod("POST");
            /*
             * Mobile networks and self-hosted webhook endpoints can be slow to
             * accept or finish a request. These timeouts favor delivery
             * reliability while still letting WorkManager retry stalled sends.
             */
            this.connection.setConnectTimeout(30000);
            this.connection.setReadTimeout(60000);
            this.connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            this.connection.setRequestProperty("User-Agent", "sms-webhook-relay Webhook");

        } catch (Exception e) {
            Log.e("SmsWebhookRelay", "setup connection error: " + e);
            this.error = RESULT_ERROR;
        }
    }

    public void setJsonHeaders(String headers) {
        JSONObject headersObj;
        try {
            headersObj = new JSONObject(headers);
            Iterator<String> keys = headersObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (headersObj.get(key) instanceof JSONObject) {
                    Log.e("SmsWebhookRelay", "only string supported in json");
                    continue;
                }

                Object value = headersObj.get(key);
                if (!(value instanceof String)) {
                    Log.e("SmsWebhookRelay", "only string header values are supported");
                    continue;
                }

                this.connection.setRequestProperty(key, (String) value);
            }
        } catch (JSONException e) {
            Log.e("SmsWebhookRelay", "headers error: " + e);
            this.error = RESULT_ERROR;
        }
    }

    public void setIgnoreSsl(boolean ignoreSsl) {
        this.ignoreSsl = ignoreSsl;
    }

    public void setUseChunkedMode(boolean useChunkedMode) {
        this.useChunkedMode = useChunkedMode;
    }

    @SuppressLint({"AllowAllHostnameVerifier"})
    public String execute() {
        if (this.error != null) {
            Log.e("SmsWebhookRelay", "Request execution skipped due to initialization error");
            return this.error;
        }

        String result = RESULT_SUCCESS;

        // Calculate actual UTF-8 byte length once for both logging and Content-Length
        int utf8ByteLength = this.payload.getBytes(StandardCharsets.UTF_8).length;


        try {
            if (this.connection instanceof HttpsURLConnection) {
                ((HttpsURLConnection) this.connection).setSSLSocketFactory(
                        new TLSSocketFactory(this.ignoreSsl)
                );

                if (this.ignoreSsl) {
                    ((HttpsURLConnection) this.connection).setHostnameVerifier(new AllowAllHostnameVerifier());
                }
            }

            this.connection.setDoOutput(true);
            if (this.useChunkedMode) {
                this.connection.setChunkedStreamingMode(0);
            } else {
                this.connection.setFixedLengthStreamingMode(utf8ByteLength);
            }

            OutputStream out = new BufferedOutputStream(this.connection.getOutputStream());

            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8));

            writer.write(this.payload);
            writer.flush();
            writer.close();
            out.close();

            try {
                BufferedReader reader = new BufferedReader(new InputStreamReader(this.connection.getInputStream()));
                StringBuilder responseContent = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    responseContent.append(line).append("\n");
                }
                reader.close();
            } catch (IOException e) {
                Log.w("SmsWebhookRelay", "Could not read response content: " + e.getMessage());
                Log.w("SmsWebhookRelay", "IOException type: " + e.getClass().getSimpleName());
                if (e.getCause() != null) {
                    Log.w("SmsWebhookRelay", "IOException cause: " + e.getCause().getMessage());
                }
                // Fall back to just closing the stream
                try {
                    BufferedInputStream inputStream = new BufferedInputStream(this.connection.getInputStream());
                    inputStream.close();
                } catch (IOException fallbackException) {
                    Log.w("SmsWebhookRelay", "Failed to close input stream: " + fallbackException.getMessage());
                }
            }

            int responseCode = this.connection.getResponseCode();

            // Log response headers
            for (String headerName : this.connection.getHeaderFields().keySet()) {
                if (headerName != null) {
                }
            }

            if (responseCode >= 200 && responseCode < 300) {
                result = RESULT_SUCCESS;
            } else if (responseCode >= 400 && responseCode < 500) {
                Log.e("SmsWebhookRelay", "Client error: " + responseCode);
                result = RESULT_ERROR;
            } else {
                Log.e("SmsWebhookRelay", "Server error or other: " + responseCode);
                result = RESULT_RETRY;
            }
        } catch (NoSuchAlgorithmException e) {
            Log.e("SmsWebhookRelay", "ssl algorithm error: " + e);
            result = RESULT_ERROR;
        } catch (KeyManagementException e) {
            Log.e("SmsWebhookRelay", "ssl factory error: " + e);
            result = RESULT_ERROR;
        } catch (IOException e) {
            Log.e("SmsWebhookRelay", "Network IO error: " + e.getMessage());
            Log.e("SmsWebhookRelay", "IOException type: " + e.getClass().getSimpleName());
            Log.e("SmsWebhookRelay", "Full exception details: " + e.toString());
            if (e.getCause() != null) {
                Log.e("SmsWebhookRelay", "IOException cause: " + e.getCause().getMessage());
                Log.e("SmsWebhookRelay", "Cause type: " + e.getCause().getClass().getSimpleName());
            }

            // Log connection details for debugging
            if (this.connection != null) {
                try {
                    Log.e("SmsWebhookRelay", "Connection URL: " + this.connection.getURL());
                    Log.e("SmsWebhookRelay", "Connection method: " + this.connection.getRequestMethod());
                    Log.e("SmsWebhookRelay", "Connection timeout: " + this.connection.getConnectTimeout());
                    Log.e("SmsWebhookRelay", "Read timeout: " + this.connection.getReadTimeout());
                } catch (Exception debugException) {
                    Log.e("SmsWebhookRelay", "Failed to log connection details: " + debugException.getMessage());
                }
            }

            /*
             * Some lightweight webhook servers close the response stream early
             * after accepting the request body. Treat only these narrow protocol
             * quirks as success; transient transport failures still retry.
             */
            if (e.getMessage() != null && e.getMessage().contains("unexpected end of stream")) {
                Log.w("SmsWebhookRelay", "Server closed connection unexpectedly, treating as success");
                result = RESULT_SUCCESS;
            } else if (e instanceof java.net.ProtocolException && e.getMessage() != null &&
                    e.getMessage().contains("expected") && e.getMessage().contains("bytes but received")) {
                Log.w("SmsWebhookRelay", "Content-Length mismatch from server, treating as success");
                result = RESULT_SUCCESS;
            } else if (e instanceof java.net.SocketTimeoutException) {
                Log.w("SmsWebhookRelay", "Connection timeout, will retry");
                result = RESULT_RETRY;
            } else if (e instanceof java.net.UnknownHostException) {
                Log.e("SmsWebhookRelay", "Unknown host, network configuration error");
                result = RESULT_ERROR;
            } else if (e instanceof java.net.ConnectException) {
                Log.w("SmsWebhookRelay", "Connection refused, server may be down - will retry");
                result = RESULT_RETRY;
            } else {
                Log.w("SmsWebhookRelay", "Other IO error, will retry: " + e.getClass().getSimpleName());
                result = RESULT_RETRY;
            }
        } finally {
            if (this.connection != null) {
                this.connection.disconnect();
            }
        }

        return result;
    }
}
