package com.flipkart.integration;

import com.flipkart.model.Actor;
import com.flipkart.model.Product;
import com.flipkart.model.ProductStatus;
import com.flipkart.repository.ProductRepository;
import com.flipkart.repository.impl.InMemoryProductRepository;
import com.flipkart.seed.DataSeeder;
import com.flipkart.service.ProductService;
import com.flipkart.service.impl.ProductServiceImpl;
import com.flipkart.util.SequentialIdGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("integration")
class ProductBrowseSearchIntegrationTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-11-24T10:00:00Z");
    private static final Actor ADMIN = Actor.admin("admin");

    private ProductRepository productRepository;
    private ProductService productService;

    @BeforeEach
    void setUp() {
        productRepository = new InMemoryProductRepository();
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        DataSeeder seeder = new DataSeeder(
                productRepository,
                new SequentialIdGenerator("PRD-", 1001, 4),
                fixedClock
        );
        int inserted = seeder.seedProducts();
        assertEquals(15, inserted);

        productService = new ProductServiceImpl(productRepository);
    }

    @Test
    void ac1_adminListsAll15AndShopperBrowses14InNameOrderExcludingHidden() {
        List<Product> allProducts = productService.listAllProducts(ADMIN);
        assertEquals(15, allProducts.size());

        List<Product> activeProducts = productService.browseActiveProducts();
        assertEquals(14, activeProducts.size());
        assertTrue(activeProducts.stream().noneMatch(p -> p.getStatus() == ProductStatus.HIDDEN));
        assertTrue(activeProducts.stream().noneMatch(p -> "Old Model Speaker".equals(p.getName())));

        List<String> actualNames = activeProducts.stream().map(Product::getName).toList();
        List<String> expectedSortedNames = actualNames.stream()
                .sorted(Comparator.comparing(String::toLowerCase))
                .toList();
        assertEquals(expectedSortedNames, actualNames);
    }

    @Test
    void ac2_searchNormalizesCaseWhitespaceAndMatchesNameCategoryAndDescription() {
        List<Product> upper = productService.searchActiveProducts("LAPTOP");
        List<Product> paddedLower = productService.searchActiveProducts(" laptop ");
        List<Product> prefix = productService.searchActiveProducts("lap");

        assertEquals(1, upper.size());
        assertEquals("Laptop Pro 15", upper.get(0).getName());
        assertEquals(upper, paddedLower);
        assertEquals(upper, prefix);

        List<Product> byCategory = productService.searchActiveProducts("Books");
        assertEquals(3, byCategory.size());
        assertTrue(byCategory.stream().allMatch(p -> "Books".equals(p.getCategory())));

        List<Product> byDescriptionFragment = productService.searchActiveProducts("noise cancellation");
        assertEquals(1, byDescriptionFragment.size());
        assertEquals("Wireless Headphones", byDescriptionFragment.get(0).getName());
    }

    @Test
    void ac3_hiddenProductIsFoundByAdminSearchButNeverByGuestSearch() {
        List<Product> adminResults = productService.searchAllProducts(ADMIN, "Old Model Speaker");
        assertEquals(1, adminResults.size());
        assertEquals("Old Model Speaker", adminResults.get(0).getName());
        assertEquals(ProductStatus.HIDDEN, adminResults.get(0).getStatus());

        List<Product> guestByName = productService.searchActiveProducts("Old Model Speaker");
        List<Product> guestByDescription = productService.searchActiveProducts("hidden status");
        List<Product> guestByCategory = productService.searchActiveProducts("Home and Kitchen");

        assertTrue(guestByName.isEmpty());
        assertTrue(guestByDescription.isEmpty());
        assertFalse(guestByCategory.isEmpty());
        assertTrue(guestByCategory.stream().noneMatch(p -> p.getStatus() == ProductStatus.HIDDEN));
    }

    @Test
    void ac4_seededProductIdsAreSequentialPrd1001ToPrd1015WithNoDuplicates() {
        List<Product> allProducts = productService.listAllProducts(ADMIN);
        Set<String> actualIds = new HashSet<>(allProducts.stream().map(Product::getId).toList());
        assertEquals(15, actualIds.size());

        Set<String> expectedIds = new HashSet<>(
                IntStream.rangeClosed(1001, 1015)
                        .mapToObj(n -> "PRD-" + n)
                        .toList()
        );
        assertEquals(expectedIds, actualIds);
    }
}
