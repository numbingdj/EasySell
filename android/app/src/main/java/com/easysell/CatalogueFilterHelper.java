package com.easysell;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java filter and sort utility for seller catalogues on the Home Dashboard.
 */
public final class CatalogueFilterHelper {

    public enum SortOrder {
        NEWEST,
        OLDEST,
        NAME_ASC,
        NAME_DESC
    }

    private CatalogueFilterHelper() {
    }

    /**
     * Filters {@code source} by case-insensitive substring match against {@link Catalogue#getName()}
     * and sorts according to {@code sortOrder} without mutating {@code source}.
     */
    public static List<Catalogue> filterAndSort(
            List<Catalogue> source,
            String query,
            SortOrder sortOrder
    ) {
        if (source == null || source.isEmpty()) {
            return Collections.emptyList();
        }

        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Catalogue> filtered = new ArrayList<>(source.size());

        for (Catalogue catalogue : source) {
            if (catalogue == null) {
                continue;
            }
            if (normalizedQuery.isEmpty()) {
                filtered.add(catalogue);
            } else {
                String name = catalogue.getName();
                if (name != null && name.toLowerCase(Locale.ROOT).contains(normalizedQuery)) {
                    filtered.add(catalogue);
                }
            }
        }

        SortOrder effectiveOrder = sortOrder == null ? SortOrder.NEWEST : sortOrder;
        filtered.sort(createComparator(effectiveOrder));
        return filtered;
    }

    private static Comparator<Catalogue> createComparator(SortOrder sortOrder) {
        switch (sortOrder) {
            case OLDEST:
                return (a, b) -> {
                    int dateCmp = compareDatesAscending(a.getCreatedAt(), b.getCreatedAt());
                    if (dateCmp != 0) {
                        return dateCmp;
                    }
                    return compareNamesAscending(a.getName(), b.getName());
                };
            case NAME_ASC:
                return (a, b) -> {
                    int nameCmp = compareNamesAscending(a.getName(), b.getName());
                    if (nameCmp != 0) {
                        return nameCmp;
                    }
                    return compareDatesDescending(a.getCreatedAt(), b.getCreatedAt());
                };
            case NAME_DESC:
                return (a, b) -> {
                    int nameCmp = compareNamesAscending(b.getName(), a.getName());
                    if (nameCmp != 0) {
                        return nameCmp;
                    }
                    return compareDatesDescending(a.getCreatedAt(), b.getCreatedAt());
                };
            case NEWEST:
            default:
                return (a, b) -> {
                    int dateCmp = compareDatesDescending(a.getCreatedAt(), b.getCreatedAt());
                    if (dateCmp != 0) {
                        return dateCmp;
                    }
                    return compareNamesAscending(a.getName(), b.getName());
                };
        }
    }

    private static int compareDatesDescending(Date a, Date b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        return Long.compare(b.getTime(), a.getTime());
    }

    private static int compareDatesAscending(Date a, Date b) {
        if (a == null && b == null) {
            return 0;
        }
        if (a == null) {
            return 1;
        }
        if (b == null) {
            return -1;
        }
        return Long.compare(a.getTime(), b.getTime());
    }

    private static int compareNamesAscending(String a, String b) {
        String safeA = a == null ? "" : a;
        String safeB = b == null ? "" : b;
        return safeA.compareToIgnoreCase(safeB);
    }
}
