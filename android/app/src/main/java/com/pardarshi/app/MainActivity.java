package com.pardarshi.app;

import com.getcapacitor.BridgeActivity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import com.capacitorjs.plugins.splashscreen.SplashScreenPlugin;

public class MainActivity extends BridgeActivity {
    private static boolean fullScreenIntentPermissionChecked;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(SplashScreenPlugin.class);
        super.onCreate(savedInstanceState);
        promptForFullScreenIntentPermission();
    }

    private void promptForFullScreenIntentPermission() {
        if (Build.VERSION.SDK_INT < 34 || fullScreenIntentPermissionChecked) {
            return;
        }
        fullScreenIntentPermissionChecked = true;

        NotificationManager notificationManager = getSystemService(NotificationManager.class);
        if (notificationManager == null || notificationManager.canUseFullScreenIntent()) {
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Enable urgent alerts")
            .setMessage("Allow full-screen access for urgent PARDARSHI alerts.")
            .setNegativeButton("Not now", null)
            .setPositiveButton("Settings", (dialog, which) -> {
                Intent settingsIntent = new Intent(
                    android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                    Uri.parse("package:" + getPackageName())
                );
                startActivity(settingsIntent);
            })
            .show();
    }
}