package com.easysell;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import androidx.lifecycle.Lifecycle;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.easysell.utils.ProfileSnapshotCache;
import com.easysell.utils.ThemeHelper;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class EasySellSmokeInstrumentedTest {

    @Test
    public void themeHelperAndProfileSnapshotCache_persistAndReloadOnDevice() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences(ThemeHelper.PREFS_NAME, Context.MODE_PRIVATE);

        String originalTheme = ThemeHelper.getSavedThemeMode(context);
        try {
            ThemeHelper.saveAndApplyThemeMode(context, ThemeHelper.MODE_DARK);
            assertEquals(ThemeHelper.MODE_DARK, ThemeHelper.getSavedThemeMode(context));
        } finally {
            ThemeHelper.saveAndApplyThemeMode(context, originalTheme);
        }

        String testUid = "instrumented_test_uid";
        try {
            ProfileSnapshotCache.mergeEditedFields(
                    prefs,
                    testUid,
                    "Test Co",
                    "testco",
                    "Owner",
                    "+919999999999",
                    "27ABCDE1234F1Z5",
                    "12 Main St",
                    "help@test.co",
                    "020123456",
                    "9876543210",
                    "Warehouse 2",
                    null,
                    null
            );
            JSONObject reloaded = ProfileSnapshotCache.read(prefs, testUid);
            assertNotNull(reloaded);
            assertEquals("Test Co", reloaded.optString("businessName"));
            assertEquals("testco", reloaded.optString("storeHandle"));
        } finally {
            prefs.edit().remove("profile_snapshot_" + testUid).apply();
        }
    }

    @Test
    public void fullScreenImageActivity_handlesMissingUrlGracefully() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent missingUrlIntent = new Intent(context, FullScreenImageActivity.class);
        try (ActivityScenario<FullScreenImageActivity> scenario = ActivityScenario.launch(missingUrlIntent)) {
            assertTrue(
                    scenario.getState() == Lifecycle.State.DESTROYED
                            || scenario.getState() == Lifecycle.State.CREATED
                            || scenario.getState() == Lifecycle.State.RESUMED
            );
        }
    }
}
