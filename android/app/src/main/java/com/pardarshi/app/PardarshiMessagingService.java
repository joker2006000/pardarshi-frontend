package com.pardarshi.app;

import android.content.Intent;
import android.os.Build;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.capacitorjs.plugins.pushnotifications.MessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class PardarshiMessagingService extends MessagingService {
    private static final String TAG = "PardarshiMessaging";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
    }

    @Override
    public void onMessageReceived(RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        if (!"true".equals(data.get("alarm"))) {
            super.onMessageReceived(remoteMessage);
            return;
        }

        String title = data.containsKey("title") ? data.get("title") : remoteMessage.getNotification() == null
            ? null : remoteMessage.getNotification().getTitle();
        String body = data.containsKey("body") ? data.get("body") : remoteMessage.getNotification() == null
            ? null : remoteMessage.getNotification().getBody();
        String url = data.containsKey("url") ? data.get("url") : "/mobile-start";
        String taskId = data.get("task_id");

        Intent alarmIntent = new Intent(this, AlarmForegroundService.class)
            .setAction(AlarmForegroundService.ACTION_START)
            .putExtra(AlarmForegroundService.EXTRA_TITLE, title)
            .putExtra(AlarmForegroundService.EXTRA_BODY, body)
            .putExtra(AlarmForegroundService.EXTRA_URL, url)
            .putExtra(AlarmForegroundService.EXTRA_TASK_ID, taskId);

        try {
            ContextCompat.startForegroundService(this, alarmIntent);
        } catch (IllegalStateException exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && exception instanceof android.app.ForegroundServiceStartNotAllowedException) {
                Log.w(TAG, "The alarm foreground-service start was not allowed; posting an alert notification.", exception);
            } else {
                Log.w(TAG, "Unable to start the alarm foreground service; posting an alert notification.", exception);
            }
            AlarmForegroundService.postFallbackNotification(this, title, body, url, taskId);
        } catch (SecurityException exception) {
            Log.w(TAG, "Alarm foreground-service start was denied; posting an alert notification.", exception);
            AlarmForegroundService.postFallbackNotification(this, title, body, url, taskId);
        }
    }
}
