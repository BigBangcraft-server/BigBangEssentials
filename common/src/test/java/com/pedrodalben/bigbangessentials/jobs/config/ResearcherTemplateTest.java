package com.pedrodalben.bigbangessentials.jobs.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ResearcherTemplateTest {
    @Test void requiresTheSpecializationBridgeWhenNeeded() {
        assertEquals("cobblemon", JobsConfigLoader.professionIntegration("researcher", "cobblemon"));
        assertEquals("cobblemon_trainers", JobsConfigLoader.professionIntegration("trainer", "cobblemon"));
        assertEquals("cobblemon_raids", JobsConfigLoader.professionIntegration("raider", "cobblemon"));
        assertEquals("custom", JobsConfigLoader.professionIntegration("raider", "custom"));
        assertNull(JobsConfigLoader.professionIntegration("miner", null));
    }

    @Test void captureAndDexAreSiblingActions() {
        var actions = JsonParser.parseString(JobsConfigLoader.buildResearcherJson()).getAsJsonObject().getAsJsonObject("actions");
        assertEquals(1000, actions.getAsJsonObject("POKEMON-CAPTURED").getAsJsonObject("cobblemon:mewtwo").get("xp").getAsInt());
        assertTrue(actions.has("DEX-ENTRY-ADDED"));
    }

    @Test void repairsOnlyTheOldDefaultAndBacksItUpOnce(@TempDir Path dir) throws Exception {
        var file = dir.resolve("researcher.json");
        String target = JobsConfigLoader.buildResearcherJson();
        String broken = target.replace("1000}},\"DEX", "1000}}},\"DEX");
        Files.writeString(file, broken);
        JobsConfigLoader.repairLegacyResearcher(file);
        JobsConfigLoader.repairLegacyResearcher(file);
        assertEquals(target, Files.readString(file));
        try (var backups = Files.list(dir)) {
            var others = backups.filter(p -> !p.equals(file)).toList();
            assertEquals(1, others.size());
            assertEquals(broken, Files.readString(others.getFirst()));
        }
        for (String custom : new String[]{target.replace("500,", "42,"), broken.replace("500,", "42,"), "{"}) {
            Files.writeString(file, custom);
            JobsConfigLoader.repairLegacyResearcher(file);
            assertEquals(custom, Files.readString(file));
        }
    }
}
