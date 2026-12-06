package com.easysell;

import androidx.appcompat.app.AppCompatDelegate;

import com.easysell.utils.ThemeHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ThemeHelperTest {

    @Test
    public void normalizeMode_mapsKnownAndUnknownValues() {
        assertEquals(ThemeHelper.MODE_LIGHT, ThemeHelper.normalizeMode("light"));
        assertEquals(ThemeHelper.MODE_LIGHT, ThemeHelper.normalizeMode("LIGHT"));
        assertEquals(ThemeHelper.MODE_DARK, ThemeHelper.normalizeMode("dark"));
        assertEquals(ThemeHelper.MODE_DARK, ThemeHelper.normalizeMode("DARK"));
        assertEquals(ThemeHelper.MODE_SYSTEM, ThemeHelper.normalizeMode("system"));
        assertEquals(ThemeHelper.MODE_SYSTEM, ThemeHelper.normalizeMode(null));
        assertEquals(ThemeHelper.MODE_SYSTEM, ThemeHelper.normalizeMode("unknown"));
    }

    @Test
    public void resolveNightMode_returnsMatchingAppCompatDelegateFlag() {
        assertEquals(AppCompatDelegate.MODE_NIGHT_NO, ThemeHelper.resolveNightMode(ThemeHelper.MODE_LIGHT));
        assertEquals(AppCompatDelegate.MODE_NIGHT_YES, ThemeHelper.resolveNightMode(ThemeHelper.MODE_DARK));
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, ThemeHelper.resolveNightMode(ThemeHelper.MODE_SYSTEM));
        assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, ThemeHelper.resolveNightMode(null));
    }
}
