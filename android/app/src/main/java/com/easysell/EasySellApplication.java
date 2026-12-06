package com.easysell;

import android.app.Application;
import com.cloudinary.android.MediaManager;
import com.easysell.utils.ThemeHelper;
import com.google.firebase.FirebaseApp;
import java.util.HashMap;
import java.util.Map;

public class EasySellApplication extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // Apply user-selected appearance preference (System default, Light, or Dark).
        ThemeHelper.applySavedTheme(this);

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
