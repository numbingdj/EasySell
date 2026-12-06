package com.easysell;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ProductAndCatalogModelTest {

    @Test
    public void product_defaultsVisibleInCatalogueToTrue_andStoresSimpleAndVariantFields() {
        Product product = new Product();
        assertTrue(product.isVisibleInCatalogue());
        assertFalse(product.isHasVariants());

        product.setId("prod-101");
        product.setCatalogueId("cat-1");
        product.setUserId("seller-1");
        product.setTitle("Brass Diya Set");
        product.setDescription("Handcrafted brass diyas");
        product.setTags(Arrays.asList("festive", "brass"));
        product.setMedia(Collections.singletonList(new MediaItem("https://cdn.example/diya.jpg", "image")));
        product.setSku("SKU-DIYA-01");
        product.setPrice(450.0);
        product.setDiscountedPrice(399.0);
        product.setPriceUnit("per set");
        product.setMinOrderQty(2);
        product.setInStock(true);
        product.setAvailableQuantity(120);
        product.setHideWhenOutOfStock(true);
        product.setAllowBackorders(false);
        product.setTaxRate(12.0);
        product.setWeight(0.8);
        product.setWeightUnit("kg");
        product.setVisibleInCatalogue(false);

        Dimension dim = new Dimension();
        dim.setLength(15.0);
        dim.setWidth(10.0);
        dim.setHeight(5.0);
        dim.setUnit("cm");
        product.setDimensions(dim);

        PriceSlab slab = new PriceSlab(10, 50, 350.0);
        product.setBulkDiscounts(Collections.singletonList(slab));

        Map<String, String> customFields = new LinkedHashMap<>();
        customFields.put("Finish", "Antique");
        product.setCustomFields(customFields);

        assertEquals("prod-101", product.getId());
        assertEquals("Brass Diya Set", product.getTitle());
        assertEquals(399.0, product.getDiscountedPrice(), 0.001);
        assertEquals(12.0, product.getTaxRate(), 0.001);
        assertFalse(product.isVisibleInCatalogue());
        assertEquals(15.0, product.getDimensions().getLength(), 0.001);
        assertEquals("cm", product.getDimensions().getUnit());
        assertEquals(350.0, product.getBulkDiscounts().get(0).getPricePerUnit(), 0.001);
        assertEquals("Antique", product.getCustomFields().get("Finish"));
        assertEquals("image", product.getMedia().get(0).getType());
    }

    @Test
    public void productVariant_preservesOptionsModifierStockAndBarcode() {
        ProductVariant variant = new ProductVariant();
        Map<String, String> options = new LinkedHashMap<>();
        options.put("Color", "Indigo");
        options.put("Size", "M");

        variant.setOptions(options);
        variant.setImageUrl("https://cdn.example/indigo-m.jpg");
        variant.setSkuOverride("SKU-IND-M");
        variant.setPriceModifier(50.0);
        variant.setQuantity(25);
        variant.setInStock(true);
        variant.setBarcode("8901234567890");

        Product parent = new Product();
        parent.setHasVariants(true);
        parent.setVariantOptions(Collections.singletonMap("Color", Arrays.asList("Indigo", "Ivory")));
        parent.setVariants(Collections.singletonList(variant));

        assertTrue(parent.isHasVariants());
        List<ProductVariant> variants = parent.getVariants();
        assertEquals(1, variants.size());
        assertEquals("Indigo", variants.get(0).getOptions().get("Color"));
        assertEquals("8901234567890", variants.get(0).getBarcode());
        assertEquals(50.0, variants.get(0).getPriceModifier(), 0.001);
        assertTrue(variants.get(0).isInStock());
    }

    @Test
    public void catalogueSellerProfileAndRequests_storeExpectedFields() {
        Catalogue catalogue = new Catalogue("Winter Collection", "seller-9", "https://cdn.example/cat.jpg");
        Date now = new Date(1_700_000_000_000L);
        catalogue.setId("cat-9");
        catalogue.setCreatedAt(now);
        assertEquals("cat-9", catalogue.getId());
        assertEquals("Winter Collection", catalogue.getName());
        assertEquals("seller-9", catalogue.getUserId());
        assertEquals(now, catalogue.getCreatedAt());

        SellerProfile profile = new SellerProfile();
        profile.setBusinessName("Bharat Textiles");
        profile.setOwnerName("Aarav Mehta");
        profile.setGstin("08AAAAA0000A1Z5");
        assertEquals("Bharat Textiles", profile.getBusinessName());
        assertEquals("08AAAAA0000A1Z5", profile.getGstin());

        UserRequest userRequest = new UserRequest(
                "buyer-1", "Kiran Stores", "kiran@example.com", "9999999999",
                "27BBBBB1111B1Z2", "pending", "bharat-textiles"
        );
        userRequest.setBusinessName("Kiran Wholesale");
        userRequest.setAddress("Surat");
        assertEquals("buyer-1", userRequest.getUid());
        assertEquals("pending", userRequest.getStatus());
        assertEquals("Kiran Wholesale", userRequest.getBusinessName());

        RewardClaimRequest claim = new RewardClaimRequest();
        claim.setDocId("claim-1");
        claim.setBuyerUid("buyer-1");
        claim.setPointsCost(500L);
        claim.setStatus("PENDING");
        assertEquals("claim-1", claim.getDocId());
        assertEquals(Long.valueOf(500L), claim.getPointsCost());
        assertNull(claim.getFulfilledAt());
    }
}
