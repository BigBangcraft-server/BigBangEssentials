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
            if (count < 1 || count > 21) throw new IllegalArgumentException("Use de 1 a 21 itens por categoria");
        }
    }

    private static void validate(String id, String name, String icon, String description) {
        if (!GemShop.validId(id) || name.isBlank() || name.length() > 40 || description.isBlank()
            || description.length() > 80 || !icon.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Entrada inválida: " + id);
    }

    public static GemCatalog defaults() {
        var wings = new Category("asas", "Asas", "minecraft:elytra", "Visuais vitalícios • Sem desgaste");
        var colors = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime", "pink",
            "gray", "cyan", "purple", "blue", "brown", "green", "red", "black");
        return new GemCatalog(List.of(wings), IntStream.rangeClosed(1, 15).mapToObj(i -> {
            String n = String.format(Locale.ROOT, "%02d", i);
            return new Product("wing_" + n, "asas", "Asas " + n, "minecraft:" + colors.get(i-1) + "_dye",
                "Skin permanente • Sem bônus de voo", 50);
        }).toList());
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
