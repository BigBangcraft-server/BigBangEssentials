package com.pedrodalben.bigbangessentials.rankup;

import com.pedrodalben.bigbangessentials.BigBangEssentials;
import com.pedrodalben.bigbangessentials.api.EconomyAPI;
import com.pedrodalben.bigbangessentials.api.economy.DatabaseEconomyService;
import com.pedrodalben.bigbangessentials.api.permissions.PermissionAPI;
import com.pedrodalben.bigbangessentials.database.DatabaseManager;
import com.pedrodalben.bigbangessentials.permissions.ExternalPermissionAdapter;
import com.pedrodalben.bigbangessentials.rankup.config.RankupConfig;
import com.pedrodalben.bigbangessentials.rankup.domain.RankupRank;
import com.pedrodalben.bigbangessentials.rankup.service.RankProgressionApiImpl;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class RankupLookupDatabaseExecutorTest {
    @TempDir Path temp;

    @Test
    void sqliteExecutorCanResolveRankAndProgressionWithoutWaitingForItsOwnBalanceQuery() throws Exception {
        Path configFile = temp.resolve("database.json");
        Files.writeString(configFile, """
                {"enabled":true,"required":true,"type":"SQLITE","sqlite":{"file":"%s"}}
                """.formatted(temp.resolve("rankup.db").toString().replace("\\", "\\\\")));

        UUID player = UUID.randomUUID();
        var permissions = Mockito.mock(ExternalPermissionAdapter.class);
        Mockito.when(permissions.isAvailable()).thenReturn(true);
        Mockito.when(permissions.getPrimaryGroup(player)).thenReturn("member");
        Mockito.when(permissions.getInheritedGroups(player)).thenReturn(Set.of("member", "aprendiz"));

        var config = new RankupConfig();
        config.addRank(rank("member", 0, true));
        config.addRank(rank("aprendiz", 1, true));
        config.addRank(rank("desativado", 2, false));
        config.addRank(rank("desafiante", 3, true));

        var manager = RankupManager.getInstance();
        var configField = RankupManager.class.getDeclaredField("config");
        configField.setAccessible(true);
        Object previousConfig = configField.get(manager);
        var previousAdapter = PermissionAPI.getExternalAdapter();
        boolean wasStopping = BigBangEssentials.isServerStopping();
        var db = DatabaseManager.getInstance();
        db.shutdown();
        try (var resources = Mockito.mockStatic(ResourceUtil.class, Mockito.CALLS_REAL_METHODS)) {
            resources.when(() -> ResourceUtil.getConfigFile("database.json")).thenReturn(configFile.toFile());
            db.initialize();
            assertTrue(db.isReady());
            BigBangEssentials.setServerStoppingForTest(false);
            configField.set(manager, config);
            PermissionAPI.setExternalAdapter(permissions);

            var economy = new DatabaseEconomyService(db);
            var api = new RankProgressionApiImpl(manager, manager.getTransitionService());
            var executor = db.getExecutor();
            var thread = executor.querySingle("SELECT 1", null, row -> {
                try (var balance = Mockito.mockStatic(EconomyAPI.class)) {
                    // A nested balance lookup would enqueue on this same SQLite executor.
                    // Bound the wait so the regression can fail without leaving a deadlocked test.
                    balance.when(() -> EconomyAPI.getBalance(player))
                            .thenAnswer(call -> economy.getBalanceDecimalAsync(player).get(250, TimeUnit.MILLISECONDS));
                    assertEquals("aprendiz", manager.getCurrentRank(player).id());
                    assertEquals("desafiante", manager.getNextRank(player).id());
                    assertEquals("aprendiz", api.getCurrentRank(player).orElseThrow().id());
                    assertEquals("aprendiz", api.getProgression(player).currentRankId());
                    balance.verifyNoInteractions();
                    return Thread.currentThread().getName();
                }
            }).get(8, TimeUnit.SECONDS).orElseThrow();
            assertTrue(thread.startsWith("BigBangEssentials-Database-"));
            assertTrue(executor.ping().get(2, TimeUnit.SECONDS));

            Mockito.when(permissions.isAvailable()).thenReturn(false);
            assertNull(manager.getCurrentRank(player));
            assertNull(manager.getNextRank(player));
            Mockito.when(permissions.isAvailable()).thenReturn(true);
            db.shutdown();
            assertNull(manager.getCurrentRank(player));
            assertNull(manager.getNextRank(player));
        } finally {
            PermissionAPI.setExternalAdapter(previousAdapter);
            configField.set(manager, previousConfig);
            BigBangEssentials.setServerStoppingForTest(wasStopping);
            db.shutdown();
        }
    }

    private static RankupRank rank(String id, int order, boolean enabled) {
        return new RankupRank(id, order, id, null, null, null, null, null, enabled);
    }
}
