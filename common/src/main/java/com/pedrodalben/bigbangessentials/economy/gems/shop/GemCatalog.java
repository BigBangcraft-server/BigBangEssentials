package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.IntStream;

public record GemCatalog(List<Category> categories, List<Product> products) {
    public record Category(String id, String name, String icon, String description) {}
    public record Product(String id, String category, String name, String icon, String description, long price) {}

    public GemCatalog {
        categories = List.copyOf(categories);
        products = List.copyOf(products);
        if (categories.isEmpty() || categories.size() > 21 || products.isEmpty())
            throw new IllegalArgumentException("Quantidade de categorias ou produtos inválida");
        Set<String> ids = new HashSet<>();
        for (var c : categories) {
            validate(c.id, c.name, c.icon, c.description);
            if (!ids.add(c.id)) throw new IllegalArgumentException("Categoria repetida");
        }
        Set<String> seen = new HashSet<>();
        for (var p : products) {
            validate(p.id, p.name, p.icon, p.description);
            if (!seen.add(p.id) || !ids.contains(p.category) || p.price <= 0 ||
                    (p.id.startsWith("wing_") && !GemsApi.isWing(p.id)))
                throw new IllegalArgumentException("Produto inválido ou repetido: " + p.id);
        }
        for (var c : categories) {
            long count = products.stream().filter(p -> p.category.equals(c.id)).count();
            if (count < 1 || count > 2 * PAGE_SIZE) throw new IllegalArgumentException("Use de 1 a 42 itens por categoria");
        }
    }

    static final int PAGE_SIZE = 21;

    // Keep the original position of small collections, notably the wing model grid.
    // For larger collections the stable ID resolves ties and restores the page after a refresh.
    List<List<Product>> pages(String category) {
        var items = products.stream().filter(p -> category.equals(p.category())).collect(
            java.util.stream.Collectors.toCollection(ArrayList::new));
        if (items.size() > PAGE_SIZE) {
            var order = java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"));
            order.setStrength(java.text.Collator.PRIMARY);
            items.sort(Comparator.comparing(Product::name, order).thenComparing(Product::id));
        }
        var pages = new ArrayList<List<Product>>();
        for (int from = 0; from < items.size(); from += PAGE_SIZE)
            pages.add(List.copyOf(items.subList(from, Math.min(from + PAGE_SIZE, items.size()))));
        return List.copyOf(pages);
    }

    static int pageOf(List<List<Product>> pages, String anchor) {
        if (anchor != null)
            for (int i = 0; i < pages.size(); i++)
                for (var item : pages.get(i)) if (item.id().equals(anchor)) return i;
        return 0;
    }

    private static void validate(String id, String name, String icon, String description) {
        if (!GemShop.validId(id) || name.isBlank() || name.length() > 40 || description.isBlank()
            || description.length() > 80 || !icon.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Entrada inválida: " + id);
    }

    public static GemCatalog defaults() {
        var wings = new Category("asas", "Asas", "minecraft:elytra", "Visuais vitalícios • Sem desgaste");
        var names = List.of("Monarca Solar", "Dragão de Jade", "Véu Fantasma", "Mariposa do Eclipse",
            "Fada do Orvalho", "Ametista Imperial", "Maré de Coral", "Fênix de Brasa", "Geada Boreal",
            "Flor de Lótus", "Serafim Dourado", "Morcego Rubro", "Engrenagem a Vapor", "Raio Cobalto",
            "Lua Crescente");
        var icons = List.of("honeycomb", "emerald", "phantom_membrane", "echo_shard", "lily_of_the_valley",
            "amethyst_cluster", "brain_coral", "blaze_powder", "blue_ice", "pink_petals", "gold_ingot",
            "redstone", "copper_grate", "lapis_lazuli", "nether_star");
        return new GemCatalog(List.of(wings), IntStream.rangeClosed(1, 15).mapToObj(i -> {
            String n = String.format(Locale.ROOT, "%02d", i);
            return new Product("wing_" + n, "asas", names.get(i-1), "minecraft:" + icons.get(i-1),
                "Asa permanente • Sem slot ou desgaste", 50);
        }).toList());
    }

    GemCatalog storefront() {
        var items=products.stream().filter(p -> !Wardrobe.reserved(p.category,p.id)).toList();
        if (items.size()==products.size()) return this;
        var groups=categories.stream().filter(c -> items.stream().anyMatch(p -> p.category.equals(c.id))).toList();
        return new GemCatalog(groups,items);
    }

    public static GemCatalog load(Predicate<String> knownIcon) throws IOException {
        return read(ResourceUtil.getConfigPath("gem_shop.json"), knownIcon);
    }

    public static GemCatalog read(Path path, Predicate<String> knownIcon) throws IOException {
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        if (Files.notExists(path)) {
            Files.createDirectories(path.getParent());
            Files.writeString(path, gson.toJson(defaults()), StandardOpenOption.CREATE_NEW);
        }
        var result = Objects.requireNonNull(gson.fromJson(Files.readString(path), GemCatalog.class));
        if (result.products.stream().anyMatch(p -> !knownIcon.test(p.icon))
            || result.categories.stream().anyMatch(c -> !knownIcon.test(c.icon)))
            throw new IllegalArgumentException("Ícone desconhecido");
        return result;
    }
}
