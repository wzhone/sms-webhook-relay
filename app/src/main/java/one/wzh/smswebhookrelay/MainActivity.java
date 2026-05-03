package one.wzh.smswebhookrelay;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {

    private ForwardingConfigAdapter listAdapter;
    private RecyclerView recyclerView;
    private View emptyState;
    private ActivityResultLauncher<Intent> configActivityLauncher;

    private static final int PERMISSION_CODE = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configActivityLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(),
                result -> {
                    if (result.getResultCode() == RESULT_OK) {
                        refreshConfigList();
                    }
                }
        );
        setContentView(R.layout.activity_main);

        // Set up toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        startForwardingService();

        if (!requestRequiredPermissions()) {
            proceedAfterPermissionCheck();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != PERMISSION_CODE) {
            return;
        }
        proceedAfterPermissionCheck();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.action_bar_menu, menu);
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();

        if (id == R.id.action_bar_add) {
            Intent intent = new Intent(this, ConfigActivity.class);
            configActivityLauncher.launch(intent);
        } else if (id == R.id.action_bar_syslogs) {
            Intent intent = new Intent(this, SyslogActivity.class);
            startActivity(intent);
        } else if (id == R.id.action_bar_battery_optimization) {
            openBatteryOptimizationSettings();
        }

        return super.onOptionsItemSelected(item);
    }

    private boolean requestRequiredPermissions() {
        ArrayList<String> permissions = new ArrayList<>();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.RECEIVE_SMS);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }

        if (permissions.isEmpty()) {
            return false;
        }

        ActivityCompat.requestPermissions(
                this,
                permissions.toArray(new String[0]),
                PERMISSION_CODE
        );
        return true;
    }

    private void proceedAfterPermissionCheck() {
        // Restarting is idempotent and refreshes the notification after POST_NOTIFICATIONS is granted.
        startForwardingService();
        requestIgnoreBatteryOptimizations();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED) {
            showList();
        } else {
            showInfo(getResources().getString(R.string.permission_needed));
        }
    }

    private void startForwardingService() {
        Intent intent = new Intent(this, SmsForwardingForegroundService.class);
        /*
         * The service is started from the visible activity. This avoids the
         * Android 12+ background-start restrictions and gives OEM battery
         * managers an ongoing notification to associate with the app.
         */
        ContextCompat.startForegroundService(this, intent);
    }

    private void requestIgnoreBatteryOptimizations() {
        PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
        if (powerManager == null || powerManager.isIgnoringBatteryOptimizations(getPackageName())) {
            return;
        }

        try {
            /*
             * This project is intended for sideloaded/self-hosted use. Requesting
             * the whitelist directly is the most practical path on heavily
             * customized Android builds, although OEMs may still require extra
             * autostart/background settings outside standard Android APIs.
             */
            Intent intent = new Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())
            );
            if (!openSettingsIntent(intent)) {
                openAppSettings();
            }
        } catch (RuntimeException e) {
            openAppSettings();
        }
    }

    private void openBatteryOptimizationSettings() {
        /*
         * The overflow menu should always open something visible. The direct
         * whitelist request can no-op once the app is already exempt, so manual
         * navigation uses the system settings screen first and then falls back
         * to this app's details page for OEM ROMs that hide the standard panel.
         */
        if (!openSettingsIntent(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
            openAppSettings();
        }
    }

    private void openAppSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", getPackageName(), null));
        if (!openSettingsIntent(intent)) {
            openSettingsIntent(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private boolean openSettingsIntent(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void showList() {
        showInfo("");

        recyclerView = findViewById(R.id.recycler_view);
        emptyState = findViewById(R.id.empty_state);

        ArrayList<ForwardingConfig> configs = ForwardingConfig.getAll(this);

        listAdapter = new ForwardingConfigAdapter(configs, new ForwardingConfigAdapter.Listener() {
            @Override
            public void onEdit(ForwardingConfig config) {
                Intent intent = new Intent(MainActivity.this, ConfigActivity.class);
                intent.putExtra(ConfigActivity.EXTRA_IS_EDIT_MODE, true);
                intent.putExtra(ConfigActivity.EXTRA_CONFIG_KEY, config.getKey());
                configActivityLauncher.launch(intent);
            }

            @Override
            public void onDataSetChanged() {
                updateEmptyState();
            }
        });
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(listAdapter);
        updateEmptyState();
    }

    private void showInfo(String text) {
        TextView notice = findViewById(R.id.info_notice);
        View noticeCard = findViewById(R.id.info_notice_card);
        notice.setText(text);
        boolean hasText = text != null && text.length() > 0;
        noticeCard.setVisibility(hasText ? View.VISIBLE : View.GONE);
        if (hasText) {
            if (recyclerView != null) {
                recyclerView.setVisibility(View.GONE);
            }
            if (emptyState != null) {
                emptyState.setVisibility(View.GONE);
            }
        }
    }

    private void refreshConfigList() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) {
            showInfo(getResources().getString(R.string.permission_needed));
            return;
        }

        ArrayList<ForwardingConfig> configs = ForwardingConfig.getAll(this);
        if (listAdapter == null) {
            showList();
            return;
        }
        listAdapter.replaceAll(configs);
    }

    private void updateEmptyState() {
        if (recyclerView == null || emptyState == null || listAdapter == null) {
            return;
        }

        boolean isEmpty = listAdapter.getItemCount() == 0;
        recyclerView.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        emptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }
}
