package com.easysell;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

public class CatalogueFilterHelperTest {

    private static Catalogue makeCatalogue(String id, String name, Long createdAtMillis) {
        Catalogue catalogue = new Catalogue(name, "seller-1", null);
        catalogue.setId(id);
        if (createdAtMillis != null) {
            catalogue.setCreatedAt(new Date(createdAtMillis));
        }
        return catalogue;
    }

    @Test
    public void nullOrEmptySource_returnsEmptyList() {
        assertTrue(CatalogueFilterHelper.filterAndSort(null, "shoes", CatalogueFilterHelper.SortOrder.NEWEST).isEmpty());
        assertTrue(CatalogueFilterHelper.filterAndSort(null, null, null).isEmpty());
        assertTrue(CatalogueFilterHelper.filterAndSort(Collections.emptyList(), "", CatalogueFilterHelper.SortOrder.NAME_ASC).isEmpty());
    }

    @Test
    public void nullEmptyOrWhitespaceQuery_preservesAllNonNullCatalogues() {
        Catalogue older = makeCatalogue("1", "Bags", 1_000L);
        Catalogue newer = makeCatalogue("2", "Accessories", 2_000L);
        Catalogue unnamed = makeCatalogue("3", null, 3_000L);
        List<Catalogue> source = Arrays.asList(older, null, newer, unnamed);

        List<Catalogue> nullQuery = CatalogueFilterHelper.filterAndSort(
                source, null, CatalogueFilterHelper.SortOrder.NEWEST);
        assertEquals(Arrays.asList(unnamed, newer, older), nullQuery);

        List<Catalogue> emptyQuery = CatalogueFilterHelper.filterAndSort(
                source, "", CatalogueFilterHelper.SortOrder.NEWEST);
        assertEquals(Arrays.asList(unnamed, newer, older), emptyQuery);

        List<Catalogue> whitespaceQuery = CatalogueFilterHelper.filterAndSort(
                source, "   \t\n ", CatalogueFilterHelper.SortOrder.NEWEST);
        assertEquals(Arrays.asList(unnamed, newer, older), whitespaceQuery);
    }

    @Test
    public void queryMatchesNameCaseInsensitively_andSkipsNullNames() {
        Catalogue winterShoes = makeCatalogue("1", "Winter Shoes", 1_000L);
        Catalogue shoeCare = makeCatalogue("2", "shoe care", 3_000L);
        Catalogue jackets = makeCatalogue("3", "Jackets", 2_000L);
        Catalogue nullName = makeCatalogue("4", null, 4_000L);
        List<Catalogue> source = Arrays.asList(winterShoes, shoeCare, jackets, nullName);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "  SHOE ", CatalogueFilterHelper.SortOrder.NEWEST);

        assertEquals(Arrays.asList(shoeCare, winterShoes), result);
    }

    @Test
    public void queryWithNoMatches_returnsEmptyList() {
        List<Catalogue> source = Arrays.asList(
                makeCatalogue("1", "Electronics", 1_000L),
                makeCatalogue("2", null, 2_000L)
        );

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "furniture", CatalogueFilterHelper.SortOrder.NAME_ASC);

        assertTrue(result.isEmpty());
    }

    @Test
    public void sortNewest_ordersDescendingByDate_nullCreatedAtLast_tiesByNameAsc() {
        Catalogue oldest = makeCatalogue("1", "Zebra", 1_000L);
        Catalogue tieB = makeCatalogue("2", "beta", 2_000L);
        Catalogue tieA = makeCatalogue("3", "Alpha", 2_000L);
        Catalogue newest = makeCatalogue("4", "Omega", 5_000L);
        Catalogue nullDateB = makeCatalogue("5", "Delta", null);
        Catalogue nullDateA = makeCatalogue("6", "charlie", null);

        List<Catalogue> source = Arrays.asList(oldest, nullDateB, tieB, newest, nullDateA, tieA);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "", CatalogueFilterHelper.SortOrder.NEWEST);

        assertEquals(Arrays.asList(newest, tieA, tieB, oldest, nullDateA, nullDateB), result);
    }

    @Test
    public void nullSortOrder_defaultsToNewest() {
        Catalogue older = makeCatalogue("1", "A", 1_000L);
        Catalogue newer = makeCatalogue("2", "B", 2_000L);
        List<Catalogue> source = Arrays.asList(older, newer);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(source, null, null);

        assertEquals(Arrays.asList(newer, older), result);
    }

    @Test
    public void sortOldest_ordersAscendingByDate_nullCreatedAtLast_tiesByNameAsc() {
        Catalogue oldest = makeCatalogue("1", "Zebra", 1_000L);
        Catalogue tieB = makeCatalogue("2", "beta", 2_000L);
        Catalogue tieA = makeCatalogue("3", "Alpha", 2_000L);
        Catalogue newest = makeCatalogue("4", "Omega", 5_000L);
        Catalogue nullDateB = makeCatalogue("5", "Delta", null);
        Catalogue nullDateA = makeCatalogue("6", "charlie", null);

        List<Catalogue> source = Arrays.asList(newest, nullDateB, tieB, oldest, nullDateA, tieA);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "", CatalogueFilterHelper.SortOrder.OLDEST);

        assertEquals(Arrays.asList(oldest, tieA, tieB, newest, nullDateA, nullDateB), result);
    }

    @Test
    public void sortNameAsc_ordersCaseInsensitively_tiesByNewestFirst() {
        Catalogue alphaOld = makeCatalogue("1", "alpha", 1_000L);
        Catalogue alphaNew = makeCatalogue("2", "Alpha", 3_000L);
        Catalogue alphaNullDate = makeCatalogue("3", "ALPHA", null);
        Catalogue beta = makeCatalogue("4", "beta", 2_000L);
        Catalogue nullName = makeCatalogue("5", null, 4_000L);

        List<Catalogue> source = Arrays.asList(beta, alphaOld, nullName, alphaNullDate, alphaNew);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "", CatalogueFilterHelper.SortOrder.NAME_ASC);

        assertEquals(Arrays.asList(nullName, alphaNew, alphaOld, alphaNullDate, beta), result);
    }

    @Test
    public void sortNameDesc_ordersCaseInsensitively_tiesByNewestFirst() {
        Catalogue alphaOld = makeCatalogue("1", "alpha", 1_000L);
        Catalogue alphaNew = makeCatalogue("2", "Alpha", 3_000L);
        Catalogue alphaNullDate = makeCatalogue("3", "ALPHA", null);
        Catalogue beta = makeCatalogue("4", "beta", 2_000L);
        Catalogue nullName = makeCatalogue("5", null, 4_000L);

        List<Catalogue> source = Arrays.asList(alphaOld, beta, alphaNullDate, nullName, alphaNew);

        List<Catalogue> result = CatalogueFilterHelper.filterAndSort(
                source, "", CatalogueFilterHelper.SortOrder.NAME_DESC);

        assertEquals(Arrays.asList(beta, alphaNew, alphaOld, alphaNullDate, nullName), result);
    }

    @Test
    public void filterAndSort_doesNotMutateInputList() {
        Catalogue c1 = makeCatalogue("1", "Zeta", 1_000L);
        Catalogue c2 = makeCatalogue("2", "Alpha", 3_000L);
        Catalogue c3 = makeCatalogue("3", "Mid", 2_000L);
        List<Catalogue> originalOrder = Arrays.asList(c1, c2, c3);
        List<Catalogue> mutableSource = new ArrayList<>(originalOrder);
        List<Catalogue> unmodifiableSource = Collections.unmodifiableList(originalOrder);

        List<Catalogue> sortedFromMutable = CatalogueFilterHelper.filterAndSort(
                mutableSource, "", CatalogueFilterHelper.SortOrder.NAME_ASC);
        List<Catalogue> filteredFromUnmodifiable = CatalogueFilterHelper.filterAndSort(
                unmodifiableSource, "a", CatalogueFilterHelper.SortOrder.NEWEST);

        assertNotSame(mutableSource, sortedFromMutable);
        assertEquals(originalOrder, mutableSource);
        assertEquals(Arrays.asList(c2, c3, c1), sortedFromMutable);
        assertEquals(Arrays.asList(c2, c1), filteredFromUnmodifiable);
    }
}
