package com.pedrodalben.bigbangessentials.fabric;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class FabricEnvironmentTest {
    @Test
    void loadsOnlyOnDedicatedServers() throws Exception {
        try (var stream = getClass().getResourceAsStream("/fabric.mod.json")) {
            assertNotNull(stream);
            var metadata = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals("bigbangessentials", metadata.get("id").getAsString());
            assertEquals("server", metadata.get("environment").getAsString());
            assertFalse(metadata.getAsJsonObject("entrypoints").has("client"));
        }
    }
}
