package com.pardarshi.app;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.graphics.BitmapFactory;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import java.io.IOException;

public class AlarmForegroundService extends Service {
    public static final String ACTION_START = "com.pardarshi.app.action.ALARM_START";
    public static final String ACTION_DISMISS = "com.pardarshi.app.action.ALARM_DISMISS";
    public static final String ACTION_OPEN_AND_STOP = "com.pardarshi.app.action.ALARM_OPEN_AND_STOP";
    public static final String ACTION_ALARM_CLOSED = "com.pardarshi.app.action.ALARM_CLOSED";
    public static final String EXTRA_TITLE = "alarm_title";
    public static final String EXTRA_BODY = "alarm_body";
    public static final String EXTRA_URL = "alarm_url";
    public static final String EXTRA_TASK_ID = "alarm_task_id";
    private static final String TAG = "PardarshiAlarm";
    private static final String ALARM_CHANNEL_ID = "pardarshi_alarm_v1";
    private static final String HISTORY_CHANNEL_ID = "pardarshi_alarm_history_v1";
    private static final String FALLBACK_CHANNEL_ID = "pardarshi_alarm_fallback_v1";
    private static final String PREFS_NAME = "pardarshi_alarm_preferences";
    private static final String PREF_TONE_URI = "alarm_tone_uri";
    private static final int FOREGROUND_ID = 8701;
    private static final int FALLBACK_ID_BASE = 0x01000000;
    private static final int HISTORY_ID_BASE = 0x02000000;
    private static final long[] VIBRATION_PATTERN = {0, 700, 500, 700};
    private static final long AUTO_STOP_MS = 60_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer mediaPlayer;
    private Vibrator vibrator;
    private String title;
    private String body;
    private String url = "/mobile-start";
    private String taskId;
    private final Runnable timeoutRunnable = () -> dismissAlarm(true);

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannels(this);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_START.equals(action)) {
            title = intent.getStringExtra(EXTRA_TITLE);
            body = intent.getStringExtra(EXTRA_BODY);
            url = intent.getStringExtra(EXTRA_URL);
            if (url == null) {
                url = "/mobile-start";
            }
            taskId = intent.getStringExtra(EXTRA_TASK_ID);
            if (taskId == null || taskId.isEmpty()) {
                taskId = String.valueOf(System.currentTimeMillis());
            }
            startAlarm();
        } else if (ACTION_OPEN_AND_STOP.equals(action)) {
            updateAlarmDetails(intent);
            dismissAlarm(false);
        } else if (ACTION_DISMISS.equals(action)) {
            updateAlarmDetails(intent);
            dismissAlarm(true);
        } else {
            stopSelf(startId);
        }
        return START_NOT_STICKY;
    }

    private void updateAlarmDetails(Intent intent) {
        if (intent == null) {
            return;
        }
        String newTitle = intent.getStringExtra(EXTRA_TITLE);
        String newBody = intent.getStringExtra(EXTRA_BODY);
        String newUrl = intent.getStringExtra(EXTRA_URL);
        String newTaskId = intent.getStringExtra(EXTRA_TASK_ID);
        if (newTitle != null) title = newTitle;
        if (newBody != null) body = newBody;
        if (newUrl != null) url = newUrl;
        if (newTaskId != null) taskId = newTaskId;
    }

    @SuppressLint("InlinedApi")
    private void startAlarm() {
        handler.removeCallbacks(timeoutRunnable);
        stopAudioAndVibration();
        Notification notification = buildAlarmNotification();
        ServiceCompat.startForeground(
            this,
            FOREGROUND_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        );
        startAlarmAudio();
        startVibration();
        handler.postDelayed(timeoutRunnable, AUTO_STOP_MS);
    }

    private Notification buildAlarmNotification() {
        Intent activityIntent = alarmActivityIntent();
        PendingIntent activityPendingIntent = PendingIntent.getActivity(
            this,
            FOREGROUND_ID,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        PendingIntent fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            FOREGROUND_ID + 1,
            activityIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        PendingIntent dismissPendingIntent = PendingIntent.getService(
            this,
            FOREGROUND_ID + 2,
            serviceActionIntent(ACTION_DISMISS),
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.logo)
            .setLargeIcon(BitmapFactory.decodeResource(getResources(), R.drawable.ic_pardarshi_alarm_logo))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(activityPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .addAction(0, "Dismiss", dismissPendingIntent)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(true)
            .build();
    }

    private Intent alarmActivityIntent() {
        return new Intent(this, AlarmActivity.class)
            .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_BODY, body)
            .putExtra(EXTRA_URL, url)
            .putExtra(EXTRA_TASK_ID, taskId);
    }

    private Intent serviceActionIntent(String action) {
        return new Intent(this, AlarmForegroundService.class)
            .setAction(action)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_BODY, body)
            .putExtra(EXTRA_URL, url)
            .putExtra(EXTRA_TASK_ID, taskId);
    }

    private void startAlarmAudio() {
        SharedPreferences preferences = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        String selectedUri = preferences.getString(PREF_TONE_URI, null);
        if (selectedUri != null && tryStartPlayer(Uri.parse(selectedUri))) {
            return;
        }
        if (tryStartBundledPlayer()) {
            return;
        }

        Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        if (alarmUri != null && tryStartPlayer(alarmUri)) {
            return;
        }
        Uri ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
        if (ringtoneUri != null) {
            tryStartPlayer(ringtoneUri);
        }
    }

    private boolean tryStartBundledPlayer() {
        MediaPlayer player = newConfiguredPlayer();
        try (AssetFileDescriptor descriptor = getResources().openRawResourceFd(R.raw.pardarshi_alarm)) {
            if (descriptor == null) {
                player.release();
                return false;
            }
            player.setDataSource(
                descriptor.getFileDescriptor(),
                descriptor.getStartOffset(),
                descriptor.getLength()
            );
            player.setLooping(true);
            player.prepare();
            player.start();
            mediaPlayer = player;
            return true;
        } catch (IOException | IllegalArgumentException | IllegalStateException exception) {
            Log.w(TAG, "Unable to play the bundled alarm sound.", exception);
            player.release();
            return false;
        }
    }

    private boolean tryStartPlayer(Uri uri) {
        MediaPlayer player = newConfiguredPlayer();
        try {
            player.setDataSource(this, uri);
            player.setLooping(true);
            player.prepare();
            player.start();
            mediaPlayer = player;
            return true;
        } catch (IOException | SecurityException | IllegalArgumentException | IllegalStateException exception) {
            Log.w(TAG, "Unable to play the selected alarm sound.", exception);
            player.release();
            return false;
        }
    }

    private MediaPlayer newConfiguredPlayer() {
        MediaPlayer player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build());
        return player;
    }

    private void startVibration() {
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager vibratorManager = getSystemService(VibratorManager.class);
            vibrator = vibratorManager == null ? null : vibratorManager.getDefaultVibrator();
        } else {
            vibrator = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        }
        if (vibrator == null || !vibrator.hasVibrator()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator.vibrate(VibrationEffect.createWaveform(VIBRATION_PATTERN, 0));
        } else {
            vibrator.vibrate(VIBRATION_PATTERN, 0);
        }
    }

    private void dismissAlarm(boolean leaveHistory) {
        handler.removeCallbacks(timeoutRunnable);
        stopAudioAndVibration();
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        if (leaveHistory) {
            postHistoryNotification(this, title, body, url, taskId);
        }
        sendBroadcast(new Intent(ACTION_ALARM_CLOSED).setPackage(getPackageName()));
        stopSelf();
    }

    private void stopAudioAndVibration() {
        if (mediaPlayer != null) {
            try {
                mediaPlayer.stop();
            } catch (IllegalStateException exception) {
                Log.w(TAG, "The alarm player was already stopped.", exception);
            }
            mediaPlayer.release();
            mediaPlayer = null;
        }
        if (vibrator != null) {
            vibrator.cancel();
            vibrator = null;
        }
    }

    public static void createNotificationChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel alarmChannel = new NotificationChannel(
            ALARM_CHANNEL_ID,
            "Urgent alarms",
            NotificationManager.IMPORTANCE_HIGH
        );
        alarmChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        alarmChannel.setSound(null, null);
        alarmChannel.enableVibration(false);
        manager.createNotificationChannel(alarmChannel);

        NotificationChannel historyChannel = new NotificationChannel(
            HISTORY_CHANNEL_ID,
            "Alarm history",
            NotificationManager.IMPORTANCE_DEFAULT
        );
        historyChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        historyChannel.setSound(null, null);
        historyChannel.enableVibration(false);
        manager.createNotificationChannel(historyChannel);

        NotificationChannel fallbackChannel = new NotificationChannel(
            FALLBACK_CHANNEL_ID,
            "Urgent alert notifications",
            NotificationManager.IMPORTANCE_HIGH
        );
        fallbackChannel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        manager.createNotificationChannel(fallbackChannel);
    }

    public static void postFallbackNotification(
        Context context,
        String title,
        String body,
        String url,
        String taskId
    ) {
        createNotificationChannels(context);
        int notificationId = FALLBACK_ID_BASE + safeTaskHash(taskId);
        Notification notification = new NotificationCompat.Builder(context, FALLBACK_CHANNEL_ID)
            .setSmallIcon(R.drawable.logo)
            .setLargeIcon(BitmapFactory.decodeResource(context.getResources(), R.drawable.ic_pardarshi_alarm_logo))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setContentIntent(mainActivityPendingIntent(context, notificationId, url))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(notificationId, notification);
        }
    }

    private static void postHistoryNotification(
        Context context,
        String title,
        String body,
        String url,
        String taskId
    ) {
        int notificationId = HISTORY_ID_BASE + safeTaskHash(taskId);
        Notification notification = new NotificationCompat.Builder(context, HISTORY_CHANNEL_ID)
            .setSmallIcon(R.drawable.logo)
            .setLargeIcon(BitmapFactory.decodeResource(context.getResources(), R.drawable.ic_pardarshi_alarm_logo))
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(mainActivityPendingIntent(context, notificationId, url))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build();
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(notificationId, notification);
        }
    }

    private static PendingIntent mainActivityPendingIntent(Context context, int requestCode, String url) {
        Uri targetUri = Uri.parse(fullUrl(url));
        Intent openIntent = new Intent(context, MainActivity.class)
            .setAction(Intent.ACTION_VIEW)
            .setData(targetUri)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(
            context,
            requestCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    static String fullUrl(String url) {
        String target = url == null ? "/mobile-start" : url;
        return target.startsWith("/") ? "https://pardarshi.online" + target : target;
    }

    private static int safeTaskHash(String taskId) {
        return (taskId == null ? String.valueOf(System.currentTimeMillis()) : taskId).hashCode() & 0x00FFFFFF;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(timeoutRunnable);
        stopAudioAndVibration();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
