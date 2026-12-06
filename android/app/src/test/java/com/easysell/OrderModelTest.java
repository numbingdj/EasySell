package com.easysell;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OrderModelTest {

    @Test
    public void getUserId_prefersNonBlankUserId_thenFallsBackToBuyerId() {
        Order order = new Order();
        assertNull(order.getUserId());

        order.setBuyerId("buyer-42");
        assertEquals("buyer-42", order.getUserId());

        order.setUserId("   ");
        assertEquals("buyer-42", order.getUserId());

        order.setUserId("user-99");
        assertEquals("user-99", order.getUserId());
    }

    @Test
    public void getResolvedDate_prefersOrderDate_thenCreatedAt_elseNull() {
        Order order = new Order();
        assertNull(order.getResolvedDate());

        Date created = new Date(1_000_000L);
        order.setCreatedAt(created);
        assertEquals(created, order.getResolvedDate());

        Date ordered = new Date(2_000_000L);
        order.setOrderDate(ordered);
        assertEquals(ordered, order.getResolvedDate());
    }

    @Test
    public void getResolvedPaymentStatus_trimsAndReturnsNullWhenBlank() {
        Order order = new Order();
        assertNull(order.getResolvedPaymentStatus());

        order.setPaymentStatus("  \t\n ");
        assertNull(order.getResolvedPaymentStatus());

        order.setPaymentStatus("  PAYMENT_UNDER_REVIEW  ");
        assertEquals("PAYMENT_UNDER_REVIEW", order.getResolvedPaymentStatus());
    }

    @Test
    public void getResolvedUtrNumber_prefersPaymentUtr_thenUtr_andTrims() {
        Order order = new Order();
        assertNull(order.getResolvedUtrNumber());

        order.setUtrNumber("  UTR111  ");
        assertEquals("UTR111", order.getResolvedUtrNumber());

        order.setPaymentUtrNumber("   ");
        assertEquals("UTR111", order.getResolvedUtrNumber());

        order.setPaymentUtrNumber("  UTR222 ");
        assertEquals("UTR222", order.getResolvedUtrNumber());
    }

    @Test
    public void getResolvedPayableAmount_followsPrecedenceAndIgnoresNonPositiveFallbacks() {
        Order order = new Order();
        order.setTotalAmount(150.25);
        assertEquals(150.25, order.getResolvedPayableAmount(), 0.0001);

        order.setOrderAmount(0.0);
        assertEquals(150.25, order.getResolvedPayableAmount(), 0.0001);

        order.setOrderAmount(250.50);
        assertEquals(250.50, order.getResolvedPayableAmount(), 0.0001);

        order.setUniquePayableAmount(-10.0);
        assertEquals(250.50, order.getResolvedPayableAmount(), 0.0001);

        order.setUniquePayableAmount(250.73);
        assertEquals(250.73, order.getResolvedPayableAmount(), 0.0001);

        order.setPaymentUniquePayableAmount(0.0);
        assertEquals(250.73, order.getResolvedPayableAmount(), 0.0001);

        order.setPaymentUniquePayableAmount(250.91);
        assertEquals(250.91, order.getResolvedPayableAmount(), 0.0001);
    }

    @Test
    public void hasPaymentRecord_checksAllPaymentFieldsAndIgnoresBlankStrings() {
        Order empty = new Order();
        assertFalse(empty.hasPaymentRecord());

        empty.setPaymentOrderId("   ");
        empty.setPaymentStatus("");
        empty.setPaymentUtrNumber(" \t ");
        empty.setUtrNumber(null);
        assertFalse(empty.hasPaymentRecord());

        Order byOrderId = new Order();
        byOrderId.setPaymentOrderId("po_123");
        assertTrue(byOrderId.hasPaymentRecord());

        Order byStatus = new Order();
        byStatus.setPaymentStatus("UTR_SUBMITTED");
        assertTrue(byStatus.hasPaymentRecord());

        Order byUtr = new Order();
        byUtr.setUtrNumber("412345678901");
        assertTrue(byUtr.hasPaymentRecord());

        Order byPaymentUtr = new Order();
        byPaymentUtr.setPaymentUtrNumber("412345678902");
        assertTrue(byPaymentUtr.hasPaymentRecord());

        Order byUniqueAmount = new Order();
        byUniqueAmount.setUniquePayableAmount(100.12);
        assertTrue(byUniqueAmount.hasPaymentRecord());

        Order byPaymentUniqueAmount = new Order();
        byPaymentUniqueAmount.setPaymentUniquePayableAmount(100.34);
        assertTrue(byPaymentUniqueAmount.hasPaymentRecord());
    }

    @Test
    public void nestedShippingAddressRewardAndOrderItem_preserveValues() {
        Order.ShippingAddress address = new Order.ShippingAddress();
        address.setName("Ramesh Traders");
        address.setPhone("9876543210");
        address.setAddress("42 Market Road");
        address.setCity("Jaipur");
        address.setPincode("302001");
        assertEquals("42 Market Road, Jaipur - 302001", address.toString());
        assertEquals("Ramesh Traders", address.getName());
        assertEquals("9876543210", address.getPhone());

        Order.RewardRedeemed reward = new Order.RewardRedeemed();
        reward.setId("rew_1");
        reward.setTitle("10% Off");
        reward.setType("PERCENTAGE");
        reward.setPointsCost(200.0);
        assertEquals("rew_1", reward.getId());
        assertEquals(200.0, reward.getPointsCost(), 0.001);

        OrderItem.PriceDetails priceDetails = new OrderItem.PriceDetails();
        priceDetails.setBaseUnitPrice(100.0);
        priceDetails.setFinalUnitPriceWithTax(118.0);
        priceDetails.setLineItemSubtotal(500.0);
        priceDetails.setLineItemTax(90.0);
        priceDetails.setLineItemTotal(590.0);
        priceDetails.setTaxRate(18.0);

        OrderItem.ProductSnapshot snapshot = new OrderItem.ProductSnapshot();
        snapshot.setTitle("Cotton Kurta");
        snapshot.setPriceUnit("per piece");
        snapshot.setTaxRate(18.0);

        OrderItem.Variant variant = new OrderItem.Variant();
        variant.setOptions(Collections.singletonMap("Size", "L"));

        OrderItem item = new OrderItem();
        item.setProductId("prod_1");
        item.setTitle("Cotton Kurta");
        item.setQuantity(5);
        item.setImageUrl("https://example.com/kurta.jpg");
        item.setPriceDetails(priceDetails);
        item.setProductSnapshot(snapshot);
        item.setVariant(variant);

        Order order = new Order();
        order.setId("ord_1");
        order.setShippingAddress(address);
        order.setRewardRedeemed(reward);
        order.setItems(Arrays.asList(item));
        order.setBillingType("withBill");
        order.setStoreHandle("mercantile-co");
        order.setBucketId("bucket-1");

        assertEquals("ord_1", order.getId());
        assertEquals(1, order.getItems().size());
        assertEquals(590.0, order.getItems().get(0).getPriceDetails().getLineItemTotal(), 0.001);
        assertEquals("L", order.getItems().get(0).getVariant().getOptions().get("Size"));
        assertEquals("per piece", order.getItems().get(0).getProductSnapshot().getPriceUnit());
    }
}
