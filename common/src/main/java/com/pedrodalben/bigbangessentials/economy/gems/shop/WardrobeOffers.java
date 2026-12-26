package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Approved catalog only. A server-edited generic shop cannot introduce a wearable or change its price. */
final class WardrobeOffers {
    private WardrobeOffers() {}
    private static final String RESOURCE = "/default-config/bigbangessentials/gem-shop/wardrobe.json";
    private static final Map<String,Long> PRICES = Map.of("head",15L,"mochila",25L,"effects",20L);

    static boolean enabled() {
        return Boolean.getBoolean("bigbangessentials.gems.shop")
            && Boolean.getBoolean("bigbangessentials.gems.wardrobe")
            && Boolean.getBoolean("bigminecraftaddons.wardrobe.preview")
            && Boolean.getBoolean("bigminecraftaddons.wardrobe.multiplayer");
    }

    private static final class Approved {
        static final Optional<GemCatalog> CATALOG = load();
    }

    private static Optional<GemCatalog> load() {
        try (var stream = WardrobeOffers.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IOException("Catálogo ausente");
            var reader = new InputStreamReader(stream, StandardCharsets.UTF_8);
            return Optional.of(validate(new Gson().fromJson(reader, GemCatalog.class)));
        } catch (IOException | RuntimeException error) {
            org.slf4j.LoggerFactory.getLogger(WardrobeOffers.class).error("Coleção indisponível", error);
            return Optional.empty();
        }
    }

    static GemCatalog validate(GemCatalog catalog) {
        Set<String> expected = new HashSet<>();
        // The preview flag controls visible models, never the signed-off server IDs.
        expected.addAll(HeadSkillXp.SKILLS.keySet());
        for (var slot : Wardrobe.Category.values())
            if (slot != Wardrobe.Category.HEAD) expected.addAll(slot.products);
        if (Wardrobe.Category.BAG.products.size()!=12 || catalog.categories().size()!=3)
            throw new IllegalArgumentException("Coleção incompleta");
        for (var item : catalog.products()) {
            String category = HeadSkillXp.SKILLS.containsKey(item.id()) ? "head"
                : Wardrobe.Category.BAG.products.contains(item.id()) ? "mochila" : "effects";
            if (!expected.remove(item.id()) || !category.equals(item.category()) || item.price()!=PRICES.get(category))
                throw new IllegalArgumentException("Oferta não aprovada");
        }
        if (catalog.products().size()!=47 || !expected.isEmpty()) throw new IllegalArgumentException("Coleção incompleta");
        return catalog;
    }

    // Headwear must remain preview-only until the 23 skill mappings have been certified.
    private static boolean saleable(String category, boolean bags) {
        return "effects".equals(category) || bags && "mochila".equals(category);
    }

    static GemCatalog append(GemCatalog base) {
        if (!enabled() || base.categories().size() > 18 || Approved.CATALOG.isEmpty()) return base;
        var extra = Approved.CATALOG.get();
        var categories = new ArrayList<>(base.categories());
        boolean bags = Wardrobe.bagsAvailable();
        for (var category : extra.categories())
            if (saleable(category.id(), bags)) categories.add(category);
        var products = new ArrayList<>(base.products());
        for (var product : extra.products())
            if (saleable(product.category(), bags)) products.add(product);
        return new GemCatalog(categories, products);
    }

    static boolean approved(GemCatalog.Product item) {
        return enabled() && saleable(item.category(), Wardrobe.bagsAvailable())
            && Approved.CATALOG.filter(c -> c.products().contains(item)).isPresent();
    }
}
