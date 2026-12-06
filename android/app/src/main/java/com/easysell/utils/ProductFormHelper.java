package com.easysell.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure form-validation, variant combination, and CSV/tag parsing helpers for Add/Edit Product flows.
 */
public final class ProductFormHelper {

    public enum EssentialsError {
        NONE,
        TITLE_REQUIRED,
        PRICE_REQUIRED,
        PRICE_NOT_POSITIVE,
        PRICE_INVALID
    }

    private ProductFormHelper() {
    }

    @NonNull
    public static EssentialsError validateEssentials(
            @Nullable String rawTitle,
            @Nullable String rawPrice,
            boolean hasVariants
    ) {
        if (rawTitle == null || rawTitle.trim().isEmpty()) {
            return EssentialsError.TITLE_REQUIRED;
        }
        if (hasVariants) {
            return EssentialsError.NONE;
        }
        String priceStr = rawPrice != null ? rawPrice.trim() : "";
        if (priceStr.isEmpty()) {
            return EssentialsError.PRICE_REQUIRED;
        }
        try {
            double price = Double.parseDouble(priceStr);
            if (price <= 0d || Double.isNaN(price) || Double.isInfinite(price)) {
                return EssentialsError.PRICE_NOT_POSITIVE;
            }
            return EssentialsError.NONE;
        } catch (NumberFormatException e) {
            return EssentialsError.PRICE_INVALID;
        }
    }

    @NonNull
    public static List<String> parseCommaSeparated(@Nullable String rawCsv) {
        List<String> items = new ArrayList<>();
        if (rawCsv == null || rawCsv.trim().isEmpty()) {
            return items;
        }
        for (String part : rawCsv.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                items.add(trimmed);
            }
        }
        return items;
    }

    @NonNull
    public static List<Map<String, String>> generateVariantCombinations(@Nullable Map<String, List<String>> optionsMap) {
        List<Map<String, String>> result = new ArrayList<>();
        if (optionsMap == null || optionsMap.isEmpty()) {
            return result;
        }
        List<String> keys = new ArrayList<>(optionsMap.keySet());
        generateCombinationsRecursive(optionsMap, keys, 0, new HashMap<>(), result);
        return result;
    }

    private static void generateCombinationsRecursive(
            Map<String, List<String>> options,
            List<String> keys,
            int index,
            Map<String, String> current,
            List<Map<String, String>> result
    ) {
        if (index == keys.size()) {
            result.add(new HashMap<>(current));
            return;
        }
        String key = keys.get(index);
        List<String> values = options.get(key);
        if (values == null || values.isEmpty()) {
            return;
        }
        for (String value : values) {
            current.put(key, value);
            generateCombinationsRecursive(options, keys, index + 1, current, result);
            current.remove(key);
        }
    }
}
