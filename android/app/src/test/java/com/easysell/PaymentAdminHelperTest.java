package com.easysell;

import com.easysell.paymentadmin.PaymentAdminHelper;
import com.easysell.paymentadmin.PaymentAdminHelper.HistoryFilter;
import com.easysell.paymentadmin.PaymentAdminRepository;
import com.easysell.paymentadmin.model.BucketDto;
import com.easysell.paymentadmin.model.PaymentOrderItem;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PaymentAdminHelperTest {

    @Test
    public void isValidUpiId_validatesExpectedFormats() {
        assertTrue(PaymentAdminHelper.isValidUpiId("merchant@okaxis"));
        assertTrue(PaymentAdminHelper.isValidUpiId(" shop.pay-01@ybl "));
        assertFalse(PaymentAdminHelper.isValidUpiId("a@b"));
        assertFalse(PaymentAdminHelper.isValidUpiId("invalid-upi"));
        assertFalse(PaymentAdminHelper.isValidUpiId(null));
    }

    @Test
    public void countActiveBuckets_countsOnlyActiveStatusCaseInsensitively() {
        BucketDto b1 = new BucketDto();
        b1.status = "ACTIVE";
        BucketDto b2 = new BucketDto();
        b2.status = "active";
        BucketDto b3 = new BucketDto();
        b3.status = "PAUSED";
        BucketDto b4 = new BucketDto();
        b4.status = "FULL";

        assertEquals(2, PaymentAdminHelper.countActiveBuckets(Arrays.asList(b1, b2, b3, b4, null)));
        assertEquals(0, PaymentAdminHelper.countActiveBuckets(null));
    }

    @Test
    public void filterHistoryOrders_filtersBySelectedHistoryBucket() {
        PaymentOrderItem reconciled = new PaymentOrderItem();
        reconciled.orderId = "o1";
        reconciled.paymentStatus = "RECONCILED";

        PaymentOrderItem disputed = new PaymentOrderItem();
        disputed.orderId = "o2";
        disputed.paymentStatus = "disputed";

        PaymentOrderItem cancelled = new PaymentOrderItem();
        cancelled.orderId = "o3";
        cancelled.paymentStatus = "CANCELLED_BY_BUYER";

        PaymentOrderItem expired = new PaymentOrderItem();
        expired.orderId = "o4";
        expired.paymentStatus = "EXPIRED";

        List<PaymentOrderItem> all = Arrays.asList(reconciled, disputed, cancelled, expired);

        assertEquals(4, PaymentAdminHelper.filterHistoryOrders(all, HistoryFilter.ALL).size());
        assertEquals(1, PaymentAdminHelper.filterHistoryOrders(all, HistoryFilter.RECONCILED).size());
        assertEquals("o2", PaymentAdminHelper.filterHistoryOrders(all, HistoryFilter.DISPUTED).get(0).orderId);
        assertEquals("o3", PaymentAdminHelper.filterHistoryOrders(all, HistoryFilter.CANCELLED).get(0).orderId);
        assertEquals("o4", PaymentAdminHelper.filterHistoryOrders(all, HistoryFilter.EXPIRED).get(0).orderId);
        assertEquals(HistoryFilter.CANCELLED, PaymentAdminHelper.mapHistoryFilterPosition(3));
        assertEquals(HistoryFilter.ALL, PaymentAdminHelper.mapHistoryFilterPosition(99));
    }

    @Test
    public void mapErrorCode_mapsDomainErrorsAndFallbacks() {
        assertEquals("Order has expired and cannot be processed.",
                PaymentAdminHelper.mapErrorCode("ORDER_EXPIRED", null));
        assertEquals("Realtime feed is unavailable right now. Please retry.",
                PaymentAdminHelper.mapErrorCode(PaymentAdminRepository.CODE_FIRESTORE_READ_FAILED, null));
        assertEquals("Custom backend details",
                PaymentAdminHelper.mapErrorCode("INVALID_INPUT", "Custom backend details"));
        assertEquals("UNKNOWN_ERR: Request failed.",
                PaymentAdminHelper.mapErrorCode("UNKNOWN_ERR", "  "));
    }
}
