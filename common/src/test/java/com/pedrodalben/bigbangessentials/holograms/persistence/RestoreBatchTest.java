package com.pedrodalben.bigbangessentials.holograms.persistence;

import com.pedrodalben.bigbangessentials.holograms.api.*;
import java.nio.file.*;
import java.util.List;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RestoreBatchTest {
    @Test void restoresPreviousFilesWhenTargetIsDirectory(@TempDir Path root) throws Exception {
        var store = new HologramPersistenceService(root);
        try {
            var original = definition("one","Original");
            var replacement = definition("one","New");
            var another = definition("two","Another");
            store.saveAll(List.of(original));
            Files.createDirectory(root.resolve("demo/two.json"));
            assertThrows(java.io.IOException.class, () ->
                store.restoreBatch(List.of(replacement,another),List.of()));
            assertEquals("Original",store.loadAll().get(0).pages().get(0).lines().get(0).text());
            Files.delete(root.resolve("demo/two.json"));
            store.restoreBatch(List.of(another),List.of(original.id()));
            assertEquals(List.of(another.id()),store.loadAll().stream().map(HologramDefinition::id).toList());
            assertFalse(Files.exists(root.resolve("demo/one.json")));
        } finally { store.shutdown(); }
    }

    private static HologramDefinition definition(String key,String text) {
        return HologramDefinition.builder("demo:"+key).ownerId("bigbangessentials:admin").persistent(true)
            .location(new HologramLocation(Level.OVERWORLD,0,64,0)).lines(List.of(text)).build();
    }
}
