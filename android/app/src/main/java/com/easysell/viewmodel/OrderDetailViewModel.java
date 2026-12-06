package com.easysell.viewmodel;

import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModel;

import com.easysell.Order;
import com.google.firebase.firestore.DocumentReference;

/**
 * Retains the loaded Order snapshot and Firestore reference across configuration/theme changes.
 */
public class OrderDetailViewModel extends ViewModel {

    @Nullable
    private String loadedOrderKey;

    @Nullable
    private Order cachedOrder;

    @Nullable
    private DocumentReference cachedOrderRef;

    @Nullable
    private String cachedDisplayOrderId;

    @Nullable
    private String cachedPaymentOrderId;

    public boolean hasCachedOrder(@Nullable String key) {
        return key != null && key.equals(loadedOrderKey) && cachedOrder != null;
    }

    public void setCachedOrder(
            @Nullable String key,
            @Nullable Order order,
            @Nullable DocumentReference ref,
            @Nullable String displayOrderId,
            @Nullable String paymentOrderId
    ) {
        this.loadedOrderKey = key;
        this.cachedOrder = order;
        this.cachedOrderRef = ref;
        this.cachedDisplayOrderId = displayOrderId;
        this.cachedPaymentOrderId = paymentOrderId;
    }

    @Nullable
    public Order getCachedOrder() {
        return cachedOrder;
    }

    @Nullable
    public DocumentReference getCachedOrderRef() {
        return cachedOrderRef;
    }

    @Nullable
    public String getCachedDisplayOrderId() {
        return cachedDisplayOrderId;
    }

    @Nullable
    public String getCachedPaymentOrderId() {
        return cachedPaymentOrderId;
    }

    public void clearCache() {
        loadedOrderKey = null;
        cachedOrder = null;
        cachedOrderRef = null;
        cachedDisplayOrderId = null;
        cachedPaymentOrderId = null;
    }
}
