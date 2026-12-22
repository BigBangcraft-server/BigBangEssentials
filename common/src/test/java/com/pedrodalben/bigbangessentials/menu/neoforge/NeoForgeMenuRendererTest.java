package com.pedrodalben.bigbangessentials.menu.neoforge;

import com.pedrodalben.bigbangessentials.menu.session.MenuContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class NeoForgeMenuRendererTest {

    @BeforeAll
    static void bootstrapMinecraft() {
        try {
            Bootstrap.bootStrap();
        } catch (Throwable ignored) {
        }
    }

    @Test
    void preservesFormAndShinyMetadataOnVanillaFallbackIcons() {
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER);
        NeoForgeMenuRenderer.markPokemon(stack, Map.of("species", "Vulpix", "form", "alolan", "shiny", "Sim"));
        var tag = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag();
        assertEquals("Vulpix", tag.getString("bma_pokemon_species"));
        assertEquals("alolan", tag.getString("bma_pokemon_form"));
        org.junit.jupiter.api.Assertions.assertTrue(tag.getBoolean("bma_pokemon_shiny"));
    }

    @Test
    void resolveLoreComponentsSplitsMultilineValuesIntoSeparateLines() {
        List<Component> components = NeoForgeMenuRenderer.resolveLoreComponents(
            List.of("<gray>Linha 1\n<yellow>Linha 2", "<green>Linha 3"),
            null,
            new MenuContext(UUID.randomUUID(), "pt_BR", Map.of(), Map.of(), "test", "test", UUID.randomUUID())
        );

        assertNotNull(components);
        assertEquals(3, components.size());
        assertEquals("Linha 1", components.get(0).getString());
        assertEquals("Linha 2", components.get(1).getString());
        assertEquals("Linha 3", components.get(2).getString());
    }

    @Test
    void resolveLoreComponentsSkipsEmptyPlaceholderOnlyLines() {
        List<Component> components = NeoForgeMenuRenderer.resolveLoreComponents(
            List.of("<gray>Antes", "{context:job_license_objectives}", "<gray>Depois"),
            null,
            new MenuContext(
                UUID.randomUUID(),
                "pt_BR",
                Map.of(),
                Map.of("job_license_objectives", ""),
                "test",
                "test",
                UUID.randomUUID()
            )
        );

        assertNotNull(components);
        assertEquals(2, components.size());
        assertEquals("Antes", components.get(0).getString());
        assertEquals("Depois", components.get(1).getString());
    }
}
