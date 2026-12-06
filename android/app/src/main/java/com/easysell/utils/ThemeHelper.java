package com.easysell.utils;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

/**
 * Persists and applies the seller's preferred theme mode (System default, Light, or Dark).
 */
public final class ThemeHelper {

    public static final String PREFS_NAME = "AdminPrefs";
    public static final String PREF_KEY_THEME_MODE = "app_theme_mode";

    public static final String MODE_SYSTEM = "system";
    public static final String MODE_LIGHT = "light";
    public static final String MODE_DARK = "dark";

    private ThemeHelper() {
    }

    @NonNull
    public static String normalizeMode(@Nullable String rawMode) {
        if (MODE_LIGHT.equalsIgnoreCase(rawMode)) {
            return MODE_LIGHT;
        }
        if (MODE_DARK.equalsIgnoreCase(rawMode)) {
            return MODE_DARK;
        }
        return MODE_SYSTEM;
    }

    public static int resolveNightMode(@Nullable String rawMode) {
        String normalized = normalizeMode(rawMode);
        switch (normalized) {
            case MODE_LIGHT:
                return AppCompatDelegate.MODE_NIGHT_NO;
            case MODE_DARK:
                return AppCompatDelegate.MODE_NIGHT_YES;
            case MODE_SYSTEM:
            default:
                return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
    }

    @NonNull
    public static String getSavedThemeMode(@NonNull Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return normalizeMode(prefs.getString(PREF_KEY_THEME_MODE, MODE_SYSTEM));
    }

    public static void applySavedTheme(@NonNull Context context) {
        AppCompatDelegate.setDefaultNightMode(resolveNightMode(getSavedThemeMode(context)));
    }

    public static void saveAndApplyThemeMode(@NonNull Context context, @Nullable String mode) {
        String normalized = normalizeMode(mode);
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREF_KEY_THEME_MODE, normalized)
                .apply();
        AppCompatDelegate.setDefaultNightMode(resolveNightMode(normalized));
    }
}
