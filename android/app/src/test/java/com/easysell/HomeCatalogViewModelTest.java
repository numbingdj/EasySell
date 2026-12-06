package com.easysell;

import com.easysell.viewmodel.HomeCatalogViewModel;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HomeCatalogViewModelTest {

    @Test
    public void cataloguesAndCounts_scopedToUserIdAndClearedCleanly() {
        HomeCatalogViewModel vm = new HomeCatalogViewModel();
        assertFalse(vm.hasCachedCatalogues("seller_1"));

        Catalogue c1 = new Catalogue();
        c1.setId("cat_1");
        c1.setName("Winter Knits");
        vm.setCatalogues("seller_1", Arrays.asList(c1));
        vm.setOrdersCountText("seller_1", "14");
        vm.setPendingRequestCount("seller_1", 3);
        vm.setFilterState("winter", CatalogueFilterHelper.SortOrder.NAME_ASC);

        assertTrue(vm.hasCachedCatalogues("seller_1"));
        assertFalse(vm.hasCachedCatalogues("seller_2"));
        assertEquals(1, vm.getCachedCatalogues().size());
        assertEquals("14", vm.getCachedOrdersCountText("seller_1"));
        assertNull(vm.getCachedOrdersCountText("seller_2"));
        assertEquals(Integer.valueOf(3), vm.getCachedPendingRequestCount("seller_1"));
        assertEquals("winter", vm.getCachedQuery());
        assertEquals(CatalogueFilterHelper.SortOrder.NAME_ASC, vm.getCachedSortOrder());

        // Switching accounts resets previous seller cache safely.
        vm.setCatalogues("seller_2", Collections.emptyList());
        assertFalse(vm.hasCachedCatalogues("seller_1"));
        assertTrue(vm.hasCachedCatalogues("seller_2"));
        assertTrue(vm.getCachedCatalogues().isEmpty());

        vm.clearCache();
        assertFalse(vm.hasCachedCatalogues("seller_2"));
        assertNull(vm.getCachedPendingRequestCount("seller_2"));
        assertEquals("", vm.getCachedQuery());
        assertEquals(CatalogueFilterHelper.SortOrder.NEWEST, vm.getCachedSortOrder());
    }
}
