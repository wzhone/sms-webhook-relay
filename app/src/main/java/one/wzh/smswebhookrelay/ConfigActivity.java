package one.wzh.smswebhookrelay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Bundle;
import android.telephony.SubscriptionManager;
import android.text.TextUtils;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.Toolbar;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Iterator;

public class ConfigActivity extends AppCompatActivity {

    private static final JsonFactory JSON_FACTORY = new JsonFactory();

    static final public String BROADCAST_KEY = "TEST_RESULT";
    public static final String EXTRA_CONFIG_KEY = "config_key";
    public static final String EXTRA_IS_EDIT_MODE = "is_edit_mode";
    
    private BroadcastReceiver testResult;
    private ForwardingConfig editingConfig;
    private boolean isEditMode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_config);

        // Set up toolbar
        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        // Check if this is edit mode
        isEditMode = getIntent().getBooleanExtra(EXTRA_IS_EDIT_MODE, false);
        if (isEditMode) {
            String configKey = getIntent().getStringExtra(EXTRA_CONFIG_KEY);
            editingConfig = ForwardingConfig.getByKey(this, configKey);
        }

        // Enable back button
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            if (isEditMode) {
                getSupportActionBar().setTitle(R.string.edit_configuration);
            } else {
                getSupportActionBar().setTitle(R.string.add_configuration);
            }
        }

        // Initialize form
        initializeForm();

        // Set up test result receiver
        setupTestResultReceiver();

        // Set up buttons
        setupButtons();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void initializeForm() {
        if (isEditMode && editingConfig != null) {
            // Initialize with existing config data
            final EditText senderInput = findViewById(R.id.input_phone);
            senderInput.setText(editingConfig.getSender());

            final EditText urlInput = findViewById(R.id.input_url);
            urlInput.setText(editingConfig.getUrl());

            final EditText templateInput = findViewById(R.id.input_json_template);
            templateInput.setText(editingConfig.getTemplate());

            final EditText headersInput = findViewById(R.id.input_json_headers);
            headersInput.setText(editingConfig.getHeaders());

            final SeekBar retriesSeekBar = findViewById(R.id.retries_slider);
            final TextView retriesValueText = findViewById(R.id.retries_value_text);
            retriesSeekBar.setProgress(editingConfig.getRetriesNumber());
            retriesValueText.setText(String.valueOf(editingConfig.getRetriesNumber()));
            
            retriesSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    retriesValueText.setText(String.valueOf(progress));
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {}
            });

            final CheckBox ignoreSslCheckbox = findViewById(R.id.input_ignore_ssl);
            ignoreSslCheckbox.setChecked(editingConfig.getIgnoreSsl());

            prepareSimSelector(editingConfig.getSimSlot());
        } else {
            // Initialize with default values for new config
            final EditText urlInput = findViewById(R.id.input_url);
            urlInput.setText(ForwardingConfig.getDefaultUrl());

            final EditText senderInput = findViewById(R.id.input_phone);
            senderInput.setText(ForwardingConfig.getDefaultSender());

            final EditText templateInput = findViewById(R.id.input_json_template);
            templateInput.setText(ForwardingConfig.getDefaultJsonTemplate());

            final EditText headersInput = findViewById(R.id.input_json_headers);
            headersInput.setText(ForwardingConfig.getDefaultJsonHeaders());

            final SeekBar retriesSeekBar = findViewById(R.id.retries_slider);
            final TextView retriesValueText = findViewById(R.id.retries_value_text);
            retriesSeekBar.setProgress(ForwardingConfig.getDefaultRetriesNumber());
            retriesValueText.setText(String.valueOf(ForwardingConfig.getDefaultRetriesNumber()));
            
            retriesSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    retriesValueText.setText(String.valueOf(progress));
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {}

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {}
            });

            prepareSimSelector(0);
        }
    }

    private void setupTestResultReceiver() {
        IntentFilter filter = new IntentFilter(BROADCAST_KEY);
        testResult = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                String result = intent.getStringExtra(BROADCAST_KEY);
                // Use runOnUiThread to ensure Toast is shown on the main thread
                runOnUiThread(() -> {
                    Toast.makeText(ConfigActivity.this, result, Toast.LENGTH_LONG).show();
                });
            }
        };
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(testResult, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(testResult, filter);
        }
    }

    private void setupButtons() {
        Button saveButton = findViewById(R.id.btn_save);
        Button testButton = findViewById(R.id.btn_test);
        Button cancelButton = findViewById(R.id.btn_cancel);

        saveButton.setOnClickListener(v -> {
            ForwardingConfig config;
            if (isEditMode && editingConfig != null) {
                config = populateConfig(editingConfig);
            } else {
                config = populateConfig(new ForwardingConfig(this));
            }
            if (config == null) {
                return;
            }
            config.save();
            
            // Return result to MainActivity
            setResult(RESULT_OK);
            finish();
        });

        testButton.setOnClickListener(v -> {
            ForwardingConfig config = populateConfig(new ForwardingConfig(this));
            testConfig(config);
        });

        cancelButton.setOnClickListener(v -> finish());
    }

    private ForwardingConfig populateConfig(ForwardingConfig config) {
        final EditText senderInput = findViewById(R.id.input_phone);
        String sender = senderInput.getText().toString().trim();
        if (TextUtils.isEmpty(sender)) {
            showInputError(senderInput, R.string.error_empty_sender);
            return null;
        }

        final EditText urlInput = findViewById(R.id.input_url);
        String url = urlInput.getText().toString().trim();
        if (TextUtils.isEmpty(url)) {
            showInputError(urlInput, R.string.error_empty_url);
            return null;
        }
        try {
            new URL(url);
        } catch (MalformedURLException e) {
            showInputError(urlInput, R.string.error_wrong_url);
            return null;
        }

        Spinner simSlotSelector = findViewById(R.id.input_sim_slot);
        int simSlot = (int) simSlotSelector.getSelectedItemId();
        config.setSimSlot(simSlot);

        final EditText templateInput = findViewById(R.id.input_json_template);
        String template = templateInput.getText().toString();
        if (!isValidJsonTemplate(template)) {
            showInputError(templateInput, R.string.error_wrong_json);
            return null;
        }

        final EditText headersInput = findViewById(R.id.input_json_headers);
        String headers = headersInput.getText().toString();
        if (!isValidJsonHeaders(headers)) {
            showInputError(headersInput, R.string.error_wrong_json_headers);
            return null;
        }

        final SeekBar retriesSeekBar = findViewById(R.id.retries_slider);
        int retriesNum = retriesSeekBar.getProgress();

        final CheckBox ignoreSslCheckbox = findViewById(R.id.input_ignore_ssl);
        boolean ignoreSsl = ignoreSslCheckbox.isChecked();

        // Always use non-chunked mode (false)
        boolean chunkedMode = false;

        config.setSender(sender);
        config.setUrl(url);
        config.setTemplate(template);
        config.setHeaders(headers);
        config.setRetriesNumber(retriesNum);
        config.setIgnoreSsl(ignoreSsl);
        config.setChunkedMode(chunkedMode);

        return config;
    }

    private void showInputError(EditText input, int messageResId) {
        input.requestFocus();
        Toast.makeText(this, messageResId, Toast.LENGTH_LONG).show();
    }

    private boolean isValidJsonTemplate(String template) {
        try {
            ForwardingConfig validationConfig = new ForwardingConfig(this);
            validationConfig.setTemplate(template);
            /*
             * Validate the rendered payload, not the raw template. The sample
             * values intentionally include JSON-sensitive characters to catch
             * templates that forget to quote string placeholders.
             */
            String renderedTemplate = validationConfig.prepareMessage(
                    "123\"sender",
                    "test message\n\"quoted\"\\slash",
                    "1"
            );
            return isStrictJsonObject(renderedTemplate);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isValidJsonHeaders(String headers) {
        try {
            if (!isStrictJsonObject(headers)) {
                return false;
            }
            JSONObject headersJson = new JSONObject(headers);
            Iterator<String> keys = headersJson.keys();
            while (keys.hasNext()) {
                Object value = headersJson.get(keys.next());
                if (!(value instanceof String)) {
                    return false;
                }
            }
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private boolean isStrictJsonObject(String value) {
        if (value == null) {
            return false;
        }

        /*
         * Android's org.json parser accepts some non-standard JSON tokens.
         * Jackson's streaming parser is used here as the stricter syntax gate,
         * while org.json remains only for simple header value extraction.
         */
        try (JsonParser parser = JSON_FACTORY.createParser(value)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return false;
            }

            int depth = 1;
            while (depth > 0) {
                JsonToken token = parser.nextToken();
                if (token == null) {
                    return false;
                }
                if (token == JsonToken.START_OBJECT || token == JsonToken.START_ARRAY) {
                    depth++;
                } else if (token == JsonToken.END_OBJECT || token == JsonToken.END_ARRAY) {
                    depth--;
                }
            }

            return parser.nextToken() == null;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private void prepareSimSelector(int selected) {
        SubscriptionManager subscriptionManager =
                (SubscriptionManager) getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
        if (subscriptionManager == null) {
            return;
        }

        int simSlots = subscriptionManager.getActiveSubscriptionInfoCountMax();
        if (simSlots > 1) {
            View label = findViewById(R.id.input_sim_slot_label);
            label.setVisibility(View.VISIBLE);

            Spinner simSlotSelector = findViewById(R.id.input_sim_slot);
            simSlotSelector.setVisibility(View.VISIBLE);

            String[] items = new String[simSlots + 1];
            items[0] = getString(R.string.any);
            for (int i = 1; i <= simSlots; i++) {
                items[i] = "sim" + i;
            }
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item, items);
            simSlotSelector.setAdapter(adapter);

            if (selected > simSlots || selected < 0) {
                selected = 0;
            }

            simSlotSelector.setSelection(selected);
        }
    }

    private void testConfig(ForwardingConfig config) {
        if (config == null) {
            return;
        }

        Thread thread = new Thread(() -> {
            String payload = config.prepareMessage(
                    "123456789", "test message", "1");
            Request request = new Request(config.getUrl(), payload);
            request.setJsonHeaders(config.getHeaders());
            request.setIgnoreSsl(config.getIgnoreSsl());
            request.setUseChunkedMode(config.getChunkedMode());

            String result = request.execute();
            String displayResult;
            if (Request.RESULT_SUCCESS.equals(result)) {
                displayResult = getString(R.string.test_success);
            } else {
                displayResult = getString(R.string.test_error);
            }

            Intent in = new Intent(BROADCAST_KEY);
            in.putExtra(BROADCAST_KEY, displayResult);
            in.setPackage(getPackageName());
            sendBroadcast(in);
        });
        thread.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (testResult != null) {
            unregisterReceiver(testResult);
        }
    }
}
