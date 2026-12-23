package com.pedrodalben.bigbangessentials.pokemarket;

import com.pedrodalben.bigbangessentials.pokemarket.menu.PokeMarketMenuIntegration;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PokeMarketMenuMigrationTest {
    private static final List<String> MENUS = List.of(
        "pokemarket_main.yml", "pokemarket_browse.yml", "pokemarket_filters.yml", "pokemarket_detail.yml", "pokemarket_buy_confirm.yml",
        "pokemarket_sell_confirm.yml", "pokemarket_claims.yml", "pokemarket_notifications.yml", "pokemarket_species.yml",
        "pokemarket_records.yml", "pokemarket_admin.yml", "pokemarket_trade_requirements.yml",
        "pokemarket_trade_accept_confirm.yml", "pokemarket_party.yml", "pokemarket_pc.yml", "pokemarket_cancel_confirm.yml",
        "pokemarket_sell_source.yml", "pokemarket_account.yml"
    );

    @Test
    void upgradesTheExactOfficialTemplatesObservedOnTheBackend() throws Exception {
        Path dir = Files.createTempDirectory("pokemarket-official");
        for (String name : List.of("pokemarket_party.yml", "pokemarket_pc.yml")) {
            try (var input = getClass().getResourceAsStream("/pokemarket/legacy-selection/" + name)) {
                Files.copy(input, dir.resolve(name));
            }
        }
        PokeMarketMenuIntegration.prepare(dir);
        for (String name : List.of("pokemarket_party.yml", "pokemarket_pc.yml")) {
            String bundled;
            try (var input = getClass().getResourceAsStream("/default-config/bigbangessentials/menus/" + name)) {
                bundled = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
            assertEquals(bundled, Files.readString(dir.resolve(name)));
            try (var files = Files.list(dir)) {
                assertEquals(1, files.filter(path -> path.getFileName().toString().startsWith(name + ".bak-")).count());
            }
        }
    }

    @Test
    void mergesOnlyKnownSelectionPresentationAndIsIdempotent() throws Exception {
        Path dir = Files.createTempDirectory("pokemarket-merge");
        for (String name : List.of("pokemarket_party.yml", "pokemarket_pc.yml")) {
            String bundled;
            try (var input = getClass().getResourceAsStream("/default-config/bigbangessentials/menus/" + name)) {
                bundled = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
            String custom = bundled.replace("minecraft:paper", "minecraft:player_head")
                .replace("&7IVs perfeitos: &f{ivs_compact}", "&7IVs perfeitos: &f{perfect_ivs}")
                .replace("      - \"&7IVs: &f{ivs_detail}\"\n", "      - \"&7UUID: &f{pokemon_uuid}\"\n")
                .replace("&cFechar", "&cSair da minha loja") + "# Personalização preservada\n";
            Path target = dir.resolve(name);
            Files.writeString(target, custom);
            PokeMarketMenuIntegration.prepare(dir);
            String migrated = Files.readString(target);
            assertEquals(bundled.replace("&cFechar", "&cSair da minha loja") + "# Personalização preservada\n", migrated);
            assertTrue(migrated.contains("pokemon_uuid: \"{pokemon_uuid}\""));
            try (var files = Files.list(dir)) {
                assertEquals(1, files.filter(path -> path.getFileName().toString().startsWith(name + ".bak-")).count());
            }
            PokeMarketMenuIntegration.prepare(dir);
            assertEquals(migrated, Files.readString(target));
            try (var files = Files.list(dir)) {
                assertEquals(1, files.filter(path -> path.getFileName().toString().startsWith(name + ".bak-")).count());
            }
        }
    }

    @Test
    void installsAllNewMenusAsSchemaTwo() throws Exception {
        Path dir = Files.createTempDirectory("pokemarket-menus");
        try {
            PokeMarketMenuIntegration.prepare(dir);
            for (String menu : MENUS) {
                assertTrue(Files.exists(dir.resolve(menu)), menu);
                assertTrue(Files.readString(dir.resolve(menu)).contains("schema-version: 2"), menu);
            }
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }

    @Test
    void keepsCustomizedLegacyMenuInsteadOfOverwritingIt() throws Exception {
        Path dir = Files.createTempDirectory("pokemarket-custom");
        Path custom = dir.resolve("pokemarket_main.yml");
        String content = "id: pokemarket_main\nschema-version: 1\nsize: 27\ntitle: custom\npages: {}\n";
        Files.writeString(custom, content);
        try {
            PokeMarketMenuIntegration.prepare(dir);
            assertEquals(content, Files.readString(custom));
            try (var files = Files.list(dir)) {
                assertTrue(files.noneMatch(path -> path.getFileName().toString().startsWith("pokemarket_main.yml.bak-")));
            }
        } finally {
            try (var files = Files.walk(dir)) {
                files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try { Files.deleteIfExists(path); } catch (Exception ignored) { }
                });
            }
        }
    }
}
