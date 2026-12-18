package com.pedrodalben.bigbangessentials.teleportation;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TeleportGateTest {
    @Test void blockedOrCancelledTeleportsNeverRunTheAction() {
        var called = new AtomicBoolean();
        var blocked = new CompletableFuture<TeleportUtil.TeleportResult>();
        TeleportUtil.runGate(blocked, action -> false, () -> { called.set(true); return true; });
        assertFalse(blocked.join().isSuccess());
        assertTrue(blocked.join().isSilent());
        assertFalse(called.get());
        var cancelled = CompletableFuture.completedFuture(TeleportUtil.TeleportResult.failure("cancelled"));
        TeleportUtil.runGate(cancelled, action -> action.getAsBoolean(), () -> { called.set(true); return true; });
        assertFalse(called.get());
    }

    @Test void actualTeleportResultControlsWhetherGateSucceeds() {
        var future = new CompletableFuture<TeleportUtil.TeleportResult>();
        TeleportUtil.runGate(future, action -> action.getAsBoolean(), () -> {
            future.complete(TeleportUtil.TeleportResult.success("done"));
            return true;
        });
        assertTrue(future.join().isSuccess());
        var failed = new CompletableFuture<TeleportUtil.TeleportResult>();
        TeleportUtil.runGate(failed, action -> action.getAsBoolean(), () -> {
            failed.complete(TeleportUtil.TeleportResult.failure("unsafe"));
            return false;
        });
        assertEquals("unsafe", failed.join().getMessage());
    }
}
