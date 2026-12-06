package com.easysell;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class CatalogueFilterHelperRegressionTest {

    private static Catalogue makeCatalogue(String id, String name, Long createdAtMillis) {
        Catalogue catalogue = new Catalogue(name, "seller-1", null);
        catalogue.setId(id);
        if (createdAtMillis != null) {
            catalogue.setCreatedAt(new Date(createdAtMillis));
        }
        return catalogue;
    }

    @Test
    public void sourceContainingOnlyNulls_returnsEmptyList() {
        List<Catalogue> onlyNulls = Arrays.asList(null, null, null);
        for (CatalogueFilterHelper.SortOrder order : CatalogueFilterHelper.SortOrder.values()) {
            assertTrue(CatalogueFilterHelper.filterAndSort(onlyNulls, "", order).isEmpty());
        }
    }

    @Test
    public void singleElementList_isPreservedAcrossAllSortOrders() {
        Catalogue only = makeCatalogue("1", "Monsoon Sale 2026", 5_000L);
        List<Catalogue> single = Collections.singletonList(only);

        for (CatalogueFilterHelper.SortOrder order : CatalogueFilterHelper.SortOrder.values()) {
            List<Catalogue> result = CatalogueFilterHelper.filterAndSort(single, "2026", order);
            assertEquals(Collections.singletonList(only), result);
        }
    }

    @Test
    public void allNullDates_sortNewestAndOldestBothTieBreakByNameAscending_withNullNameFirst() {
        Catalogue zeta = makeCatalogue("1", "Zeta", null);
        Catalogue alpha = makeCatalogue("2", "alpha", null);
        Catalogue nullName = makeCatalogue("3", null, null);
        List<Catalogue> source = Arrays.asList(zeta, nullName, alpha);

        List<Catalogue> newest = CatalogueFilterHelper.filterAndSort(
                source, null, CatalogueFilterHelper.SortOrder.NEWEST);
        List<Catalogue> oldest = CatalogueFilterHelper.filterAndSort(
                source, null, CatalogueFilterHelper.SortOrder.OLDEST);

        List<Catalogue> expected = Arrays.asList(nullName, alpha, zeta);
        assertEquals(expected, newest);
        assertEquals(expected, oldest);
    }

    @Test
    public void nameSortOrders_placeNullDatesAfterDatedEntriesOnNameTies() {
        Catalogue datedOld = makeCatalogue("1", "Sarees", 1_000L);
        Catalogue datedNew = makeCatalogue("2", "sarees", 3_000L);
        Catalogue undated = makeCatalogue("3", "SAREES", null);
        List<Catalogue> source = Arrays.asList(undated, datedOld, datedNew);

        assertEquals(
                Arrays.asList(datedNew, datedOld, undated),
                CatalogueFilterHelper.filterAndSort(source, "", CatalogueFilterHelper.SortOrder.NAME_ASC)
        );
        assertEquals(
                Arrays.asList(datedNew, datedOld, undated),
                CatalogueFilterHelper.filterAndSort(source, "", CatalogueFilterHelper.SortOrder.NAME_DESC)
        );
    }
}
