package com.pedrodalben.bigbangessentials.economy.gems.shop;

import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GemCatalogPagesTest {
    private static final String ICON = "minecraft:paper";
    private static final GemCatalog.Category HEAD = new GemCatalog.Category("head","Chapéus", ICON, "Teste");

    private static GemCatalog catalog(int count) {
        return new GemCatalog(List.of(HEAD), IntStream.rangeClosed(1, count).mapToObj(n ->
            new GemCatalog.Product("head_lab_" + n, "head", "Modelo %02d".formatted(count - n),
                ICON, "Teste", 15)).toList());
    }

    @Test void bundledHatsMatchTheSkillRegistryButAreNeverOffered() throws Exception {
        try (var in = getClass().getResourceAsStream("/default-config/bigbangessentials/gem-shop/wardrobe.json")) {
            assertNotNull(in);
            var raw = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            var catalog = WardrobeOffers.validate(new com.google.gson.Gson().fromJson(raw, GemCatalog.class));
            var pages = catalog.pages("head");
            assertEquals(List.of(21, 2), pages.stream().map(List::size).toList());
            var hats = pages.stream().flatMap(List::stream).toList();
            assertEquals(HeadSkillXp.SKILLS.keySet(), hats.stream().map(GemCatalog.Product::id)
                .collect(java.util.stream.Collectors.toSet()));
            assertTrue(hats.stream().allMatch(p -> p.price() == 15 && !WardrobeOffers.approved(p)));
        }
    }

    @Test void allHatsAppearOnceAndReturnToTheirOwnPage() {
        var catalog = catalog(23);
        var pages = catalog.pages("head");
        assertEquals(List.of(21, 2), pages.stream().map(List::size).toList());
        var all = pages.stream().flatMap(List::stream).toList();
        assertEquals(23, all.size());
        assertEquals(new HashSet<>(catalog.products()), new HashSet<>(all));
        assertEquals("Modelo 00", all.getFirst().name());
        assertEquals("Modelo 22", all.getLast().name());
        for (var item : all)
            assertTrue(pages.get(GemCatalog.pageOf(pages, item.id())).contains(item));
        assertEquals(1, GemCatalog.pageOf(pages, "head_lab_1"));
        assertEquals(0, GemCatalog.pageOf(pages, "removed"));
        assertEquals(0, GemCatalog.pageOf(pages, null));
    }

    @Test void smallCollectionsKeepOrderAndBoundariesStayInsideTheGrid() {
        var wings = GemCatalog.defaults();
        assertEquals(List.of(wings.products()), wings.pages("asas"));
        assertEquals(List.of(catalog(21).products()), catalog(21).pages("head"));
        assertEquals(List.of(21,1), catalog(22).pages("head").stream().map(List::size).toList());
        assertEquals(List.of(21,21), catalog(42).pages("head").stream().map(List::size).toList());
        assertThrows(IllegalArgumentException.class, () -> catalog(43));
        assertTrue(wings.pages("head").isEmpty());
    }

    @Test void duplicateAcrossPagesFailsAndUnapprovedHeadsNeverReachTheGenericStore() {
        var duplicated = new ArrayList<>(catalog(23).products());
        duplicated.set(22, duplicated.getFirst());
        assertThrows(IllegalArgumentException.class, () -> new GemCatalog(List.of(HEAD), duplicated));
        var wings = GemCatalog.defaults();
        var mixed = new ArrayList<>(wings.products());
        mixed.addAll(catalog(23).products());
        assertEquals(wings, new GemCatalog(List.of(wings.categories().getFirst(), HEAD), mixed).storefront());
    }
}
