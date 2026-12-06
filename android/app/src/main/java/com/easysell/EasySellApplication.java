package com.easysell;

import android.app.Application;
import com.cloudinary.android.MediaManager;
import com.google.firebase.FirebaseApp;
import java.util.HashMap;
import java.util.Map;

public class EasySellApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // Keep light-first production default while res/values-night/colors.xml stays dark-mode ready.
        androidx.appcompat.app.AppCompatDelegate.setDefaultNightMode(
                androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO);

        FirebaseApp.initializeApp(this);
        initCloudinary();
    }

    private void initCloudinary() {
        String cloudName = BuildConfig.CLOUDINARY_CLOUD_NAME;
        if (cloudName == null || cloudName.isEmpty() || cloudName.startsWith("REPLACE_WITH_")) {
            return;
        }

        Map<String, String> config = new HashMap<>();
        config.put("cloud_name", cloudName);
        config.put("secure", "true");

        try {
            MediaManager.init(this, config);
        } catch (Exception ignored) {
            // Already initialized
        }
    }
}
