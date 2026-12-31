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

    // Independent release gates. A preview never opens sales.
    private static boolean saleable(GemCatalog.Product item) {
        String category = item.category();
        if ("head".equals(category))
            return Boolean.getBoolean("bigbangessentials.gems.wardrobe.heads")
                    && Wardrobe.Category.HEAD.products.contains(item.id()) && HeadSkillXp.configuredRate(item.id()) > 0;
        return "effects".equals(category) && Boolean.getBoolean("bigbangessentials.gems.wardrobe.effects")
            || "mochila".equals(category) && Wardrobe.bagsAvailable();
    }

    static GemCatalog append(GemCatalog base) {
        if (!enabled() || base.categories().size() > 18 || Approved.CATALOG.isEmpty()) return base;
        var extra = Approved.CATALOG.get();
        var categories = new ArrayList<>(base.categories());
        boolean heads = Wardrobe.Category.HEAD.products.size() == HeadSkillXp.SKILLS.size();
        for (var category : extra.categories())
            if (heads || !"head".equals(category.id())) categories.add(category);
        var products = new ArrayList<>(base.products());
        for (var product : extra.products())
            if (heads || !"head".equals(product.category())) products.add(product);
        return new GemCatalog(categories, products);
    }

    static boolean approved(GemCatalog.Product item) {
        return enabled() && saleable(item)
            && Approved.CATALOG.filter(c -> c.products().contains(item)).isPresent();
    }
}
