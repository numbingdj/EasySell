package com.easysell.utils;

import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Lightweight SharedPreferences JSON cache for instant frame-1 Profile rendering.
 */
public final class ProfileSnapshotCache {

    private static final String TAG = "ProfileSnapshotCache";
    private static final String KEY_PREFIX = "profile_snapshot_";

    private ProfileSnapshotCache() {
    }

    @Nullable
    public static JSONObject read(@NonNull SharedPreferences prefs, @NonNull String userId) {
        String raw = prefs.getString(KEY_PREFIX + userId, null);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return new JSONObject(raw);
        } catch (JSONException e) {
            Log.w(TAG, "Ignoring malformed local profile snapshot", e);
            return null;
        }
    }

    public static void writeFromDocument(
            @NonNull SharedPreferences prefs,
            @NonNull String userId,
            @NonNull DocumentSnapshot doc
    ) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("businessName", ProfileHelper.trimOrEmpty(doc.getString("businessName")));
            obj.put("ownerName", ProfileHelper.trimOrEmpty(doc.getString("ownerName")));
            obj.put("phone", ProfileHelper.trimOrEmpty(doc.getString("phone")));
            obj.put("gstin", ProfileHelper.trimOrEmpty(doc.getString("gstin")));
            obj.put("address", ProfileHelper.trimOrEmpty(doc.getString("address")));
            obj.put("storeHandle", ProfileHelper.trimOrEmpty(doc.getString("storeHandle")));
            obj.put("customDomain", ProfileHelper.trimOrEmpty(doc.getString("customDomain")));
            obj.put("profileImageUrl", ProfileHelper.trimOrEmpty(doc.getString("profileImageUrl")));
            obj.put("signatureImageUrl", ProfileHelper.trimOrEmpty(doc.getString("signatureImageUrl")));
            obj.put("storeMode", ProfileHelper.trimOrEmpty(doc.getString("storeMode")));
            Boolean inventoryTracking = doc.getBoolean("inventoryTracking");
            obj.put("inventoryTracking", inventoryTracking == null || inventoryTracking);
            Boolean requestProductEnabled = doc.getBoolean("requestProductEnabled");
            obj.put("requestProductEnabled", requestProductEnabled != null && requestProductEnabled);
            obj.put("contactEmail", ProfileHelper.trimOrEmpty(doc.getString("contactEmail")));
            obj.put("contactPhone", ProfileHelper.trimOrEmpty(doc.getString("contactPhone")));
            obj.put("contactWhatsapp", ProfileHelper.trimOrEmpty(doc.getString("contactWhatsapp")));
            obj.put("contactAddress", ProfileHelper.trimOrEmpty(doc.getString("contactAddress")));
            Boolean rewardsEnabled = doc.getBoolean("rewardsEnabled");
            obj.put("rewardsEnabled", rewardsEnabled != null && rewardsEnabled);
            Double ppr = doc.getDouble("rewardsPointsPerRupee");
            obj.put("rewardsPointsPerRupee", ppr != null ? ppr : 1.0);

            SharedPreferences.Editor editor = prefs.edit();
            editor.putString(KEY_PREFIX + userId, obj.toString());
            String customDomain = doc.getString("customDomain");
            if (ProfileHelper.isConfigured(customDomain)) {
                editor.putString("customDomain", customDomain.trim());
                if (!prefs.contains("prefer_custom_domain")) {
                    editor.putBoolean("prefer_custom_domain", true);
                }
            }
            editor.apply();
        } catch (JSONException e) {
            Log.w(TAG, "Failed writing local profile snapshot", e);
        }
    }

    public static void mergeEditedFields(
            @NonNull SharedPreferences prefs,
            @NonNull String userId,
            @Nullable String businessName,
            @Nullable String storeHandle,
            @Nullable String ownerName,
            @Nullable String phone,
            @Nullable String gstin,
            @Nullable String address,
            @Nullable String contactEmail,
            @Nullable String contactPhone,
            @Nullable String contactWhatsapp,
            @Nullable String contactAddress,
            @Nullable String profileUrl,
            @Nullable String signatureUrl
    ) {
        try {
            JSONObject existing = read(prefs, userId);
            JSONObject obj = existing != null ? existing : new JSONObject();
            obj.put("businessName", ProfileHelper.trimOrEmpty(businessName));
            obj.put("storeHandle", ProfileHelper.normalizeStoreHandle(storeHandle));
            obj.put("ownerName", ProfileHelper.trimOrEmpty(ownerName));
            obj.put("phone", ProfileHelper.trimOrEmpty(phone));
            obj.put("gstin", ProfileHelper.trimOrEmpty(gstin));
            obj.put("address", ProfileHelper.trimOrEmpty(address));
            obj.put("contactEmail", ProfileHelper.trimOrEmpty(contactEmail));
            obj.put("contactPhone", ProfileHelper.trimOrEmpty(contactPhone));
            obj.put("contactWhatsapp", ProfileHelper.trimOrEmpty(contactWhatsapp));
            obj.put("contactAddress", ProfileHelper.trimOrEmpty(contactAddress));
            if (profileUrl != null) {
                obj.put("profileImageUrl", profileUrl.trim());
            }
            if (signatureUrl != null) {
                obj.put("signatureImageUrl", signatureUrl.trim());
            }
            prefs.edit().putString(KEY_PREFIX + userId, obj.toString()).apply();
        } catch (JSONException e) {
            Log.w(TAG, "Failed merging edited profile snapshot", e);
        }
    }
}
