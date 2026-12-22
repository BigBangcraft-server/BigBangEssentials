package com.pedrodalben.bigbangessentials.menu;

import com.google.gson.JsonParser;
import com.google.gson.JsonObject;
import com.pedrodalben.bigbangessentials.menu.integration.teleportation.provider.WarpMenuPresentation;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WarpMenuPresentationTest {
    @BeforeAll static void bootstrap() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void configuredAndUnconfiguredDestinations() {
        var config = JsonParser.parseString("""
                {"teleportation":{"warpSettings":{"menuEntries":{
                  "barco":{"icon":"minecraft:oak_boat","title":"Barco","description":"Embarque no porto."},
                  "invalido":{"icon":"missing:item","title":7,"description":false},
                  "ar":{"icon":"minecraft:air"}, "quebrado":[]
                }}}}
                """).getAsJsonObject();
        var presentation = WarpMenuPresentation.fromConfig(config);
        var boat = presentation.resolve("barco", "minecraft:overworld");
        assertEquals("minecraft:oak_boat", boat.icon());
        assertEquals("Barco", boat.title());
        assertEquals("Embarque no porto.", boat.description());
        for (String id : new String[]{"invalido", "ar", "quebrado", "sem_config"}) {
            var fallback = presentation.resolve(id, "mod:secret");
            assertEquals("minecraft:compass", fallback.icon());
            assertEquals("Destino do servidor. • Outra dimensão", fallback.description());
            assertEquals("Outra dimensão", fallback.dimension());
        }
        assertEquals("Sem config", presentation.resolve("sem_config", null).title());
        assertEquals("Nether", presentation.resolve("outro", "minecraft:the_nether").dimension());
        assertEquals("O End", presentation.resolve("outro", "minecraft:the_end").dimension());
        assertEquals("Destino do servidor. • Nether", presentation.resolve("outro", "minecraft:the_nether").description());
    }

    @Test void malformedOptionalConfigDoesNotBreakMenu() {
        var config = JsonParser.parseString("{\"teleportation\":[]}").getAsJsonObject();
        assertEquals("Destino do servidor.", WarpMenuPresentation.fromConfig(config).resolve("teste", null).description());
        assertEquals("minecraft:compass", WarpMenuPresentation.fromConfig(new JsonObject()).resolve("teste", null).icon());
    }
}
