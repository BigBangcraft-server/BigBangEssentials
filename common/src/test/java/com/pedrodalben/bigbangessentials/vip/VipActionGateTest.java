package com.pedrodalben.bigbangessentials.vip;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VipActionGateTest {
    @TempDir Path directory;

    @Test void cooldownAndDailyLimitUseTheSameLedgerAndActivitiesAreBlocked() {
        var player = mock(ServerPlayer.class);
        var server = mock(MinecraftServer.class);
        when(player.getUUID()).thenReturn(UUID.randomUUID());
        when(player.getServer()).thenReturn(server);
        var ledger = new VipUsageLedger(directory, ZoneId.of("America/Sao_Paulo"));
        var attempts = new AtomicInteger();
        try (MockedStatic<VipRuntime> runtime = mockStatic(VipRuntime.class);
             MockedStatic<VipActivityGuard> guard = mockStatic(VipActivityGuard.class)) {
            runtime.when(() -> VipRuntime.policy(player)).thenReturn(VipBenefitPolicy.forPlans(false, true, false));
            runtime.when(() -> VipRuntime.ledger(server)).thenReturn(ledger);
            guard.when(() -> VipActivityGuard.blocked(player)).thenReturn(true);
            assertEquals(VipActionGate.Outcome.BLOCKED, VipActionGate.cooldown(player, "feed", () -> { attempts.incrementAndGet(); return true; }));
            assertEquals(0, attempts.get());
            guard.when(() -> VipActivityGuard.blocked(player)).thenReturn(false);
            assertEquals(VipActionGate.Outcome.ACTION_FAILED, VipActionGate.cooldown(player, "feed", () -> false));
            assertEquals(VipActionGate.Outcome.SUCCESS, VipActionGate.cooldown(player, "feed", () -> { attempts.incrementAndGet(); return true; }));
            assertEquals(VipActionGate.Outcome.BLOCKED, VipActionGate.cooldown(player, "feed", () -> { attempts.incrementAndGet(); return true; }));
            assertEquals(1, attempts.get());
            assertEquals(VipActionGate.Outcome.ACTION_FAILED, VipActionGate.repair(player, () -> false));
            assertEquals(VipActionGate.Outcome.SUCCESS, VipActionGate.repair(player, () -> true));
            assertEquals(VipActionGate.Outcome.SUCCESS, VipActionGate.repair(player, () -> true));
            assertEquals(VipActionGate.Outcome.BLOCKED, VipActionGate.repair(player, () -> true));
        }
    }

    @Test void usersWithoutVipKeepPreviouslyGrantedPermissions() {
        var player = mock(ServerPlayer.class);
        try (MockedStatic<VipRuntime> runtime = mockStatic(VipRuntime.class)) {
            runtime.when(() -> VipRuntime.policy(player)).thenReturn(VipBenefitPolicy.forPlans(false, false, false));
            assertEquals(VipActionGate.Outcome.SUCCESS, VipActionGate.cooldown(player, "feed", () -> true));
            assertEquals(VipActionGate.Outcome.ACTION_FAILED, VipActionGate.repair(player, () -> false));
        }
    }
}
