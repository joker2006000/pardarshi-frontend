package com.pardarshi.app;

import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public class AlarmActivity extends AppCompatActivity {
    private static final String PREFS_NAME = "pardarshi_alarm_preferences";
    private static final String PREF_TONE_URI = "alarm_tone_uri";
    private static final int TONE_PICKER_REQUEST = 4207;

    private FrameLayout root;
    private LinearLayout card;
    private TextView titleView;
    private TextView bodyView;
    private String title;
    private String body;
    private String url = "/mobile-start";
    private String taskId;
    private final BroadcastReceiver alarmClosedReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            finish();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureLockScreen();
        setContentView(R.layout.activity_alarm);
        root = findViewById(R.id.alarm_root);
        card = findViewById(R.id.alarm_card);
        titleView = findViewById(R.id.alarm_title);
        bodyView = findViewById(R.id.alarm_body);
        bindIntent(getIntent());
        setupInsets();

        Button openButton = findViewById(R.id.alarm_open);
        Button dismissButton = findViewById(R.id.alarm_dismiss);
        Button soundButton = findViewById(R.id.alarm_choose_sound);
        openButton.setOnClickListener(view -> openAlert());
        dismissButton.setOnClickListener(view -> dismissAlert());
        soundButton.setOnClickListener(view -> openTonePicker());
    }

    private void configureLockScreen() {
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                    | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            );
        }
    }

    private void setupInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        int horizontalMargin = dp(24);
        int verticalMargin = dp(20);
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets systemBars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            view.post(() -> {
                int availableWidth = Math.max(
                    0,
                    view.getWidth() - systemBars.left - systemBars.right - horizontalMargin * 2
                );
                int availableHeight = Math.max(
                    0,
                    view.getHeight() - systemBars.top - systemBars.bottom - verticalMargin * 2
                );
                int maxWidth = Math.min(dp(520), availableWidth);
                int cardHeight = Math.min(dp(680), availableHeight);
                FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(maxWidth, cardHeight, Gravity.CENTER);
                card.setLayoutParams(params);
            });
            return insets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private void bindIntent(Intent intent) {
        title = intent.getStringExtra(AlarmForegroundService.EXTRA_TITLE);
        body = intent.getStringExtra(AlarmForegroundService.EXTRA_BODY);
        url = intent.getStringExtra(AlarmForegroundService.EXTRA_URL);
        taskId = intent.getStringExtra(AlarmForegroundService.EXTRA_TASK_ID);
        if (url == null) {
            url = "/mobile-start";
        }
        titleView.setText(title == null ? "" : title);
        bodyView.setText(body == null ? "" : body);
    }

    private void openTonePicker() {
        Uri existingTone = null;
        String savedTone = getSharedPreferences(PREFS_NAME, MODE_PRIVATE).getString(PREF_TONE_URI, null);
        if (savedTone != null) {
            existingTone = Uri.parse(savedTone);
        }
        Intent pickerIntent = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose alarm sound")
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingTone);
        startActivityForResult(pickerIntent, TONE_PICKER_REQUEST);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != TONE_PICKER_REQUEST || resultCode != RESULT_OK || data == null) {
            return;
        }
        Uri selectedTone = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .edit()
            .putString(PREF_TONE_URI, selectedTone == null ? null : selectedTone.toString())
            .apply();
    }

    private void openAlert() {
        sendServiceAction(AlarmForegroundService.ACTION_OPEN_AND_STOP);
        if (Build.VERSION.SDK_INT >= 26) {
            KeyguardManager keyguardManager = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguardManager != null && keyguardManager.isKeyguardLocked()) {
                keyguardManager.requestDismissKeyguard(this, null);
            }
        }
        Intent openIntent = new Intent(this, MainActivity.class)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse(AlarmForegroundService.fullUrl(url)))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(openIntent);
        finish();
    }

    private void dismissAlert() {
        sendServiceAction(AlarmForegroundService.ACTION_DISMISS);
        finish();
    }

    private void sendServiceAction(String action) {
        Intent serviceIntent = new Intent(this, AlarmForegroundService.class)
            .setAction(action)
            .putExtra(AlarmForegroundService.EXTRA_TITLE, title)
            .putExtra(AlarmForegroundService.EXTRA_BODY, body)
            .putExtra(AlarmForegroundService.EXTRA_URL, url)
            .putExtra(AlarmForegroundService.EXTRA_TASK_ID, taskId);
        startService(serviceIntent);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        bindIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(AlarmForegroundService.ACTION_ALARM_CLOSED);
        ContextCompat.registerReceiver(this, alarmClosedReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override
    protected void onStop() {
        unregisterReceiver(alarmClosedReceiver);
        super.onStop();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
