package com.easysell;

import com.easysell.config.FeatureFlags;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.AdminConfirmRequest;
import com.easysell.paymentadmin.model.AdminConfirmResult;
import com.easysell.paymentadmin.model.ApiEnvelope;
import com.easysell.paymentadmin.model.ApiErrorResponse;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.BucketStatusUpdateRequest;
import com.easysell.paymentadmin.model.CreateBucketRequest;
import com.easysell.paymentadmin.model.CursorPage;
import com.easysell.paymentadmin.model.PaymentOrderItem;
import com.easysell.paymentadmin.model.ReopenResult;
import com.easysell.paymentadmin.model.StoreClaimSyncResult;
import com.easysell.paymentadmin.model.UpdateBucketRequest;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.junit.Test;

import java.lang.reflect.Type;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class PaymentAdminContractTest {

    private final Gson gson = new Gson();

    @Test
    public void repositoryConstantsAndReadModes_areDefined() {
        assertEquals("FIRESTORE_READ_FAILED", PaymentAdminRepository.CODE_FIRESTORE_READ_FAILED);
        assertEquals("REALTIME_FALLBACK_ACTIVE", PaymentAdminRepository.CODE_REALTIME_FALLBACK_ACTIVE);
        assertEquals("REALTIME_FALLBACK_FAILED", PaymentAdminRepository.CODE_REALTIME_FALLBACK_FAILED);
        assertEquals(2, PaymentAdminRepository.RealtimeReadMode.values().length);
        assertNotNull(PaymentAdminRepository.RealtimeReadMode.valueOf("FIRESTORE_ONLY"));
        assertNotNull(PaymentAdminRepository.RealtimeReadMode.valueOf("FIRESTORE_THEN_API_SNAPSHOT"));
        // Feature flag remains accessible as a compile-time boolean contract
        boolean directReads = FeatureFlags.DIRECT_FIRESTORE_READS;
        assertTrue(directReads || !directReads);
    }

    @Test
    public void apiEnvelopeWithCursorPageOfPaymentOrders_deserializesCleanly() {
        String json = "{"
                + "\"success\":true,"
                + "\"message\":\"ok\","
                + "\"data\":{"
                + "  \"nextCursor\":1700000123456,"
                + "  \"items\":[{"
                + "    \"orderId\":\"ord_1\","
                + "    \"bucketId\":\"b_1\","
                + "    \"orderAmount\":1200.0,"
                + "    \"uniquePayableAmount\":1200.37,"
                + "    \"utrNumber\":\"412345678901\","
                + "    \"paymentProofUrl\":\"https://cdn.example/proof.png\","
                + "    \"paymentStatus\":\"UTR_SUBMITTED\","
                + "    \"createdAt\":1700000000000"
                + "  }]"
                + "}"
                + "}";

        Type type = new TypeToken<ApiEnvelope<CursorPage<PaymentOrderItem>>>() {}.getType();
        ApiEnvelope<CursorPage<PaymentOrderItem>> envelope = gson.fromJson(json, type);

        assertTrue(envelope.success);
        assertEquals("ok", envelope.message);
        assertNotNull(envelope.data);
        assertEquals(Long.valueOf(1700000123456L), envelope.data.nextCursor);
        assertEquals(1, envelope.data.items.size());
        PaymentOrderItem item = envelope.data.items.get(0);
        assertEquals("ord_1", item.orderId);
        assertEquals("b_1", item.bucketId);
        assertEquals(1200.37, item.uniquePayableAmount, 0.001);
        assertEquals("UTR_SUBMITTED", item.paymentStatus);
    }

    @Test
    public void apiErrorAndBucketRequests_serializeAndDeserializeCleanly() {
        String errJson = "{\"success\":false,\"code\":\"BUCKET_LIMIT_EXCEEDED\",\"message\":\"Limit exceeded\"}";
        ApiErrorResponse error = gson.fromJson(errJson, ApiErrorResponse.class);
        assertFalse(error.success);
        assertEquals("BUCKET_LIMIT_EXCEEDED", error.code);
        assertEquals("Limit exceeded", error.message);

        CreateBucketRequest createReq = new CreateBucketRequest();
        createReq.vendorName = "Primary UPI";
        createReq.vendorUpiId = "seller@upi";
        createReq.qrImageUrl = "https://cdn.example/qr.png";
        createReq.qrType = "DYNAMIC";
        createReq.priority = 1;
        createReq.limitAmount = 50000.0;
        CreateBucketRequest roundTripCreate = gson.fromJson(gson.toJson(createReq), CreateBucketRequest.class);
        assertEquals("seller@upi", roundTripCreate.vendorUpiId);
        assertEquals(50000.0, roundTripCreate.limitAmount, 0.001);

        UpdateBucketRequest updateReq = new UpdateBucketRequest();
        updateReq.vendorName = "Updated UPI";
        updateReq.priority = 2;
        updateReq.limitAmount = 75000.0;
        UpdateBucketRequest roundTripUpdate = gson.fromJson(gson.toJson(updateReq), UpdateBucketRequest.class);
        assertEquals(2, roundTripUpdate.priority);
        assertEquals(75000.0, roundTripUpdate.limitAmount, 0.001);

        AdminConfirmRequest confirmReq = new AdminConfirmRequest("APPROVE");
        assertEquals("APPROVE", gson.fromJson(gson.toJson(confirmReq), AdminConfirmRequest.class).action);

        BucketStatusUpdateRequest statusReq = new BucketStatusUpdateRequest("PAUSED");
        assertEquals("PAUSED", gson.fromJson(gson.toJson(statusReq), BucketStatusUpdateRequest.class).status);

        AdminConfirmResult confirmResult = gson.fromJson(
                "{\"orderId\":\"o1\",\"paymentStatus\":\"RECONCILED\",\"bucketStatus\":\"ACTIVE\",\"storeHandle\":\"shop\"}",
                AdminConfirmResult.class
        );
        assertEquals("RECONCILED", confirmResult.paymentStatus);

        ReopenResult reopenResult = gson.fromJson(
                "{\"orderId\":\"o2\",\"paymentStatus\":\"PAYMENT_UNDER_REVIEW\"}",
                ReopenResult.class
        );
        assertEquals("PAYMENT_UNDER_REVIEW", reopenResult.paymentStatus);

        StoreClaimSyncResult claimResult = gson.fromJson(
                "{\"uid\":\"u1\",\"storeHandle\":\"shop\",\"role\":\"seller\"}",
                StoreClaimSyncResult.class
        );
        assertEquals("seller", claimResult.role);

        BucketDto bucketDto = gson.fromJson(
                "{\"bucketId\":\"b1\",\"limitAmount\":10000,\"reservedAmount\":2000,\"collectedAmount\":3000,\"availableAmount\":5000,\"status\":\"ACTIVE\"}",
                BucketDto.class
        );
        assertEquals(5000.0, bucketDto.availableAmount, 0.001);
        assertEquals("ACTIVE", bucketDto.status);
    }
}
