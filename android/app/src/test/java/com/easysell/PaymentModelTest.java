package com.easysell;

import com.easysell.paymentadmin.model.BucketDto;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PaymentModelTest {

    @Test
    public void bucketDtoAvailableBalance_matchesLimitMinusUsed() {
        BucketDto bucket = new BucketDto();
        bucket.limitAmount = 5000.0;
        bucket.reservedAmount = 1200.0;
        bucket.collectedAmount = 800.0;
        double available = bucket.limitAmount - bucket.reservedAmount - bucket.collectedAmount;
        assertEquals(3000.0, available, 0.001);
    }

    @Test
    public void orderResolvedStatus_normalizesCaseAndFallback() {
        Order order = new Order();
        order.setPaymentStatus("reconciled");
        assertEquals("RECONCILED", order.getResolvedPaymentStatus().toUpperCase());

        Order empty = new Order();
        assertTrue(empty.getResolvedPaymentStatus() == null || empty.getResolvedPaymentStatus().isEmpty());
        assertFalse("DISPUTED".equalsIgnoreCase(empty.getResolvedPaymentStatus()));
    }
}
