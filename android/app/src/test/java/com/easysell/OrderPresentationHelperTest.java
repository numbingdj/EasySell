package com.easysell;

import com.easysell.utils.OrderPresentationHelper;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class OrderPresentationHelperTest {

    @Test
    public void resolveTimelineStage_mapsStatusesDeterministically() {
        assertEquals(OrderPresentationHelper.STAGE_PLACED, OrderPresentationHelper.resolveTimelineStage(null));
        assertEquals(OrderPresentationHelper.STAGE_PLACED, OrderPresentationHelper.resolveTimelineStage("Placed"));
        assertEquals(OrderPresentationHelper.STAGE_PROCESSING, OrderPresentationHelper.resolveTimelineStage("processing"));
        assertEquals(OrderPresentationHelper.STAGE_SHIPPED, OrderPresentationHelper.resolveTimelineStage("Shipped"));
        assertEquals(OrderPresentationHelper.STAGE_DELIVERED, OrderPresentationHelper.resolveTimelineStage("delivered"));
        assertEquals(OrderPresentationHelper.STAGE_DELIVERED, OrderPresentationHelper.resolveTimelineStage("COMPLETED"));
        assertEquals(OrderPresentationHelper.STAGE_CANCELLED, OrderPresentationHelper.resolveTimelineStage("cancelled"));
        assertEquals(OrderPresentationHelper.STAGE_CANCELLED, OrderPresentationHelper.resolveTimelineStage("FAILED"));
    }

    @Test
    public void formatLabelsAndAddress_produceCleanDisplayCopy() {
        assertEquals("Cancelled", OrderPresentationHelper.formatOrderStatusLabel("cancelled"));
        assertEquals("Pending Review", OrderPresentationHelper.formatOrderStatusLabel("pending_review"));
        assertEquals("Pending", OrderPresentationHelper.formatOrderStatusLabel("  "));

        assertEquals("NOT AVAILABLE", OrderPresentationHelper.formatPaymentStatusLabel(null));
        assertEquals("UTR SUBMITTED", OrderPresentationHelper.formatPaymentStatusLabel("utr_submitted"));

        assertEquals("12 Market St, Pune - 411001", OrderPresentationHelper.formatShippingAddress("12 Market St", "Pune", "411001"));
        assertEquals("Pune - 411001", OrderPresentationHelper.formatShippingAddress("", "Pune", "411001"));
        assertEquals("", OrderPresentationHelper.formatShippingAddress(null, "", null));
    }
}
