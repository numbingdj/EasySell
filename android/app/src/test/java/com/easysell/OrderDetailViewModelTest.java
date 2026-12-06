package com.easysell;

import com.easysell.viewmodel.OrderDetailViewModel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OrderDetailViewModelTest {

    @Test
    public void cachedOrder_matchesKeyAndClearsCleanly() {
        OrderDetailViewModel vm = new OrderDetailViewModel();
        assertFalse(vm.hasCachedOrder("cat1:ord1"));

        Order order = new Order();
        order.setId("ord1");
        vm.setCachedOrder("cat1:ord1", order, null, "ord1", "pay1");

        assertTrue(vm.hasCachedOrder("cat1:ord1"));
        assertFalse(vm.hasCachedOrder("cat1:ord2"));
        assertEquals("pay1", vm.getCachedPaymentOrderId());
        assertEquals("ord1", vm.getCachedDisplayOrderId());

        vm.clearCache();
        assertFalse(vm.hasCachedOrder("cat1:ord1"));
        assertNull(vm.getCachedOrder());
    }
}
