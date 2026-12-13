package com.pedrodalben.bigbangessentials.crates;

import com.pedrodalben.bigbangessentials.crates.domain.CrateKeyType;
import com.pedrodalben.bigbangessentials.crates.domain.KeyDefinition;
import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;

class CrateKeyRestartTest {
    @TempDir Path temp;

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void importedVirtualAndLegacyPhysicalKeysKeepTheirTypeOnTheSecondBoot() throws Exception {
        var keys = temp.resolve("keys.json");
        var config = temp.resolve("database.json");
        var databaseFile = temp.resolve("crates.db");
        var sqlUrl = "jdbc:sqlite:" + databaseFile;
        Files.writeString(keys, """
                [
                  {"id":"virtual_key","name":"Virtual","keyType":"VIRTUAL","virtual":false},
                  {"id":"legacy_virtual","name":"Legacy virtual","keyType":null,"virtual":true},
                  {"id":"legacy_physical","name":"Legacy"},
                  {"id":"physical_key","name":"Chave Física","keyType":"PHYSICAL",
                    "physicalItem":{"item":"minecraft:amethyst_shard","count":1}}
                ]
                """);
        Files.writeString(config, """
                {"enabled":true,"required":true,"type":"SQLITE","sqlite":{"file":"%s"}}
                """.formatted(databaseFile.toString().replace("\\", "\\\\")));

        var database = DatabaseManager.getInstance();
        var crates = CrateModuleContext.getInstance();
        database.shutdown();
        crates.shutdown();
        try (var resources = Mockito.mockStatic(ResourceUtil.class, Mockito.CALLS_REAL_METHODS)) {
            resources.when(() -> ResourceUtil.getConfigFile("keys.json")).thenReturn(keys.toFile());
            resources.when(() -> ResourceUtil.getConfigFile("database.json")).thenReturn(config.toFile());
            resources.when(() -> ResourceUtil.getConfigFile("crates.json")).thenReturn(temp.resolve("empty-crates.json").toFile());
            resources.when(() -> ResourceUtil.getConfigFile("crate_locations.json")).thenReturn(temp.resolve("empty-locations.json").toFile());

            database.initialize();
            crates.initialize();
            assertKeys(crates);
            long migrationAppliedAt = migrationTime(sqlUrl);
            reset(crates, database);

            Files.delete(keys); // The second boot reads the persisted definitions.
            database.initialize();
            crates.initialize();
            assertKeys(crates);
            assertEquals(migrationAppliedAt, migrationTime(sqlUrl));
        } finally {
            reset(crates, database);
        }
    }

    private static void assertKeys(CrateModuleContext crates) {
        assertVirtual(crates.getKeyRepository().findById("virtual_key").orElseThrow(), "Virtual");
        assertVirtual(crates.getKeyRepository().findById("legacy_virtual").orElseThrow(), "Legacy virtual");
        var legacy = crates.getKeyRepository().findById("legacy_physical").orElseThrow();
        assertEquals(CrateKeyType.PHYSICAL, legacy.getKeyType());
        assertEquals("Chave Legacy", legacy.getName());
        assertTrue(legacy.getPhysicalItem().is(Items.TRIPWIRE_HOOK));
        var physical = crates.getKeyRepository().findById("physical_key").orElseThrow();
        assertEquals(CrateKeyType.PHYSICAL, physical.getKeyType());
        assertTrue(physical.getPhysicalItem().is(Items.AMETHYST_SHARD));
    }

    private static void assertVirtual(KeyDefinition key, String name) {
        assertEquals(CrateKeyType.VIRTUAL, key.getKeyType());
        assertEquals(name, key.getName());
        assertNull(key.getPhysicalItem());
    }

    private static void reset(CrateModuleContext crates, DatabaseManager database) {
        if (crates.getKeyRepository() != null) crates.getKeyRepository().invalidateCache();
        crates.shutdown();
        database.shutdown();
    }

    private static long migrationTime(String sqlUrl) throws Exception {
        try (var db = DriverManager.getConnection(sqlUrl);
             var statement = db.createStatement();
             var row = statement.executeQuery("SELECT applied_at FROM bbe_schema_migrations WHERE version=9 AND success=1")) {
            assertTrue(row.next());
            return row.getLong("applied_at");
        }
    }
}
