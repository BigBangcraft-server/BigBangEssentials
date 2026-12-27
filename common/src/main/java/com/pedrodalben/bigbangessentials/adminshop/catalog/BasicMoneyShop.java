package com.pedrodalben.bigbangessentials.adminshop.catalog;

import com.google.gson.Gson;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HashSet;

public final class BasicMoneyShop {
    private BasicMoneyShop() {}

    public static boolean enabled() {
        return !Files.notExists(ResourceUtil.getConfigPath("bigmon-money.enabled"));
    }

    // Replace before publishing runtime indexes, including after modular or bundled fallback.
    static void apply(AdminShopCatalogV2 catalog) throws IOException {
        var removed = new HashSet<String>();
        var categories = new HashSet<String>();
        catalog.stores.forEach((id, store) -> {
            if ("money".equalsIgnoreCase(id) || "money".equalsIgnoreCase(store.currency)) {
                removed.add(id);
                categories.addAll(store.categories);
            }
        });
        removed.forEach(catalog.stores::remove);
        catalog.stores.values().forEach(store -> categories.removeAll(store.categories));
        categories.forEach(catalog.categories::remove);
        catalog.products.values().removeIf(product -> removed.contains(product.store));

        try (var stream = BasicMoneyShop.class.getResourceAsStream("/bigmon-money.json")) {
            if (stream == null) throw new IOException("Missing BigMonCraft catalog");
            var profile = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), AdminShopCatalogV2.class);
            if (!java.util.Collections.disjoint(profile.products.keySet(), catalog.products.keySet())
                    || !java.util.Collections.disjoint(profile.categories.keySet(), catalog.categories.keySet()))
                throw new IOException("Conflicting BigMonCraft catalog IDs");
            catalog.stores.putAll(profile.stores);
            catalog.categories.putAll(profile.categories);
            catalog.products.putAll(profile.products);
        }
    }
}
