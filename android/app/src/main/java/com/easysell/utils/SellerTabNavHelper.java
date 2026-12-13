package com.easysell.utils;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.IdRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.easysell.HomeActivity;
import com.easysell.OrdersActivity;
import com.easysell.PaymentAdminActivity;
import com.easysell.ProfileActivity;
import com.easysell.R;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import org.json.JSONObject;

import java.util.Locale;

/**
 * Shared 4-tab primary navigation helper for Catalog, Orders, Payments, and Store screens.
 */
public final class SellerTabNavHelper {

    public interface StoreHandleProvider {
        @Nullable
        String getStoreHandle();
    }

    private SellerTabNavHelper() {
    }

    public static void setup(
            @NonNull AppCompatActivity activity,
            @NonNull BottomNavigationView nav,
            @IdRes int selectedItemId,
            @Nullable StoreHandleProvider storeHandleProvider,
            @Nullable Runnable onReselectCurrent
    ) {
        syncSelected(nav, selectedItemId);

        nav.setOnItemSelectedListener(item -> {
            if (Boolean.TRUE.equals(nav.getTag())) {
                return true;
            }
            int itemId = item.getItemId();
            if (itemId == selectedItemId) {
                if (onReselectCurrent != null) {
                    onReselectCurrent.run();
                }
                return true;
            }

            MotionHelper.hapticTap(nav);

            if (itemId == R.id.nav_catalog) {
                Intent intent = new Intent(activity, HomeActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                MotionHelper.startActivityTransition(activity, intent);
                return true;
            } else if (itemId == R.id.nav_orders) {
                Intent intent = new Intent(activity, OrdersActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                MotionHelper.startActivityTransition(activity, intent);
                return true;
            } else if (itemId == R.id.nav_payments) {
                String handle = resolveStoreHandle(activity, storeHandleProvider);
                if (TextUtils.isEmpty(handle)) {
                    Toast.makeText(activity, R.string.home_store_handle_missing_payments, Toast.LENGTH_LONG).show();
                    return false;
                }
                Intent intent = new Intent(activity, PaymentAdminActivity.class);
                intent.putExtra("STORE_HANDLE", handle.trim().toLowerCase(Locale.ROOT));
                MotionHelper.startActivityTransition(activity, intent);
                return true;
            } else if (itemId == R.id.nav_store) {
                Intent intent = new Intent(activity, ProfileActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                MotionHelper.startActivityTransition(activity, intent);
                return true;
            }
            return false;
        });

        nav.setOnItemReselectedListener(item -> {
            if (item.getItemId() == selectedItemId && onReselectCurrent != null) {
                onReselectCurrent.run();
            }
        });
    }

    public static void syncSelected(@NonNull BottomNavigationView nav, @IdRes int selectedItemId) {
        if (nav.getSelectedItemId() == selectedItemId) {
            return;
        }
        nav.setTag(Boolean.TRUE);
        nav.setSelectedItemId(selectedItemId);
        nav.setTag(null);
    }

    @Nullable
    private static String resolveStoreHandle(
            @NonNull Context context,
            @Nullable StoreHandleProvider provider
    ) {
        if (provider != null) {
            String supplied = provider.getStoreHandle();
            if (!TextUtils.isEmpty(supplied)) {
                return supplied;
            }
        }
        SharedPreferences prefs = context.getSharedPreferences(ThemeHelper.PREFS_NAME, Context.MODE_PRIVATE);
        FirebaseUser currentUser = FirebaseAuth.getInstance().getCurrentUser();
        if (currentUser != null) {
            JSONObject cached = ProfileSnapshotCache.read(prefs, currentUser.getUid());
            if (cached != null) {
                String handle = cached.optString("storeHandle", "").trim();
                if (!handle.isEmpty()) {
                    return handle;
                }
            }
        }
        String saved = prefs.getString("storeHandle", "");
        return TextUtils.isEmpty(saved) ? null : saved;
    }
}
