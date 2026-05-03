package one.wzh.smswebhookrelay;

import android.os.Bundle;
import android.util.Log;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;

public class SyslogActivity extends AppCompatActivity {

    private TextView logsTextView;
    private static final String LOG_TAG = "SmsWebhookRelay";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_syslog);

        // Enable back button
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(getString(R.string.menu_syslog));
        }

        // Initialize views
        logsTextView = findViewById(R.id.syslogs_text);

        // Load logs
        loadSystemLogs();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.syslog_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        } else if (item.getItemId() == R.id.action_clear_logs) {
            clearLogs();
            return true;
        } else if (item.getItemId() == R.id.action_refresh_logs) {
            loadSystemLogs();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void loadSystemLogs() {
        String logs = "";
        try {
            String[] command = new String[]{"logcat", "-d", "-s", LOG_TAG + ":V", "-m", "1000"};
            Process process = Runtime.getRuntime().exec(command);

            BufferedReader bufferedReader = new BufferedReader(
                    new InputStreamReader(process.getInputStream()));

            String line;
            StringBuilder logsBuilder = new StringBuilder();
            while ((line = bufferedReader.readLine()) != null) {
                logsBuilder.append(line).append("\n");
            }
            logs = logsBuilder.toString();
            
            if (logs.isEmpty()) {
                logs = "No logs found for " + LOG_TAG;
            }
        } catch (IOException ex) {
            Log.e("SmsWebhookRelay", "Failed to get logs: " + ex.getMessage());
            logs = "Failed to get logs: " + ex.getMessage();
        }

        logsTextView.setText(logs);
    }

    private void clearLogs() {
        String[] command = new String[]{"logcat", "-c"};
        try {
            Runtime.getRuntime().exec(command);
            logsTextView.setText("Logs cleared");
        } catch (IOException e) {
            Log.e("SmsWebhookRelay", "log clear error: " + e);
            logsTextView.setText("Failed to clear logs: " + e.getMessage());
        }
    }
}
