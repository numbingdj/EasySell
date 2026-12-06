package com.easysell;

import com.easysell.utils.ProductFormHelper;

import org.junit.Test;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;

public class ProductFormHelperTest {

    @Test
    public void validateEssentials_handlesSimpleAndVariantProducts() {
        assertEquals(ProductFormHelper.EssentialsError.TITLE_REQUIRED,
                ProductFormHelper.validateEssentials("  ", "100", false));
        assertEquals(ProductFormHelper.EssentialsError.PRICE_REQUIRED,
                ProductFormHelper.validateEssentials("Mug", "", false));
        assertEquals(ProductFormHelper.EssentialsError.PRICE_NOT_POSITIVE,
                ProductFormHelper.validateEssentials("Mug", "0", false));
        assertEquals(ProductFormHelper.EssentialsError.PRICE_INVALID,
                ProductFormHelper.validateEssentials("Mug", "abc", false));
        assertEquals(ProductFormHelper.EssentialsError.NONE,
                ProductFormHelper.validateEssentials("Mug", "149.5", false));
        assertEquals(ProductFormHelper.EssentialsError.NONE,
                ProductFormHelper.validateEssentials("Variant Shirt", "", true));
    }

    @Test
    public void parseCommaSeparated_trimsAndDropsBlanks() {
        assertEquals(Arrays.asList("Red", "Blue", "Green"),
                ProductFormHelper.parseCommaSeparated(" Red, , Blue , Green "));
        assertEquals(0, ProductFormHelper.parseCommaSeparated("   ").size());
    }

    @Test
    public void generateVariantCombinations_buildsCartesianProduct() {
        Map<String, List<String>> opts = new LinkedHashMap<>();
        opts.put("Size", Arrays.asList("S", "M"));
        opts.put("Color", Arrays.asList("Red", "Blue"));

        List<Map<String, String>> combos = ProductFormHelper.generateVariantCombinations(opts);
        assertEquals(4, combos.size());
        assertEquals("S", combos.get(0).get("Size"));
        assertEquals("Red", combos.get(0).get("Color"));
        assertEquals("M", combos.get(3).get("Size"));
        assertEquals("Blue", combos.get(3).get("Color"));
    }
}
