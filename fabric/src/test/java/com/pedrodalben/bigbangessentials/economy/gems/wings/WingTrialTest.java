package com.pedrodalben.bigbangessentials.economy.gems.wings;

import com.pedrodalben.bigbangessentials.economy.gems.api.GemsApi;
import com.pedrodalben.bigbangessentials.fabric.regions.Regions;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.food.FoodData;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class WingTrialTest {
    private static String selected;
    public static String candidate(ServerPlayer player) { return selected; }

    @BeforeAll static void init() {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test void sessionAndEffects() throws Exception {
        var server = mock(MinecraftServer.class);
        var p = mock(ServerPlayer.class);
        var field = ServerPlayer.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(p, server);
        var id = UUID.randomUUID();
        when(p.getUUID()).thenReturn(id);
        when(server.isSameThread()).thenReturn(true);
        when(server.getPlayerCount()).thenReturn(1);
        doAnswer(call -> { ((Runnable)call.getArgument(0)).run(); return null; }).when(server).execute(any(Runnable.class));
        when(p.onGround()).thenReturn(true);
        var walk = new AttributeInstance(Attributes.MOVEMENT_SPEED, a -> {});
        var mine = new AttributeInstance(Attributes.BLOCK_BREAK_SPEED, a -> {});
        when(p.getAttribute(Attributes.MOVEMENT_SPEED)).thenReturn(walk);
        when(p.getAttribute(Attributes.BLOCK_BREAK_SPEED)).thenReturn(mine);
        var tool = mock(ItemStack.class);
        when(tool.is(net.minecraft.tags.ItemTags.PICKAXES)).thenReturn(true);
        when(p.getMainHandItem()).thenReturn(tool);
        double base = walk.getValue();
        var config = new Properties();
        try (var stream = getClass().getResourceAsStream("/wing-lab.properties")) { config.load(stream); }
        config.setProperty("simulation","true");
        var policy = new WingBenefits(config);
        var effects = new WingServerEffects(WingTrialTest.class.getMethod("candidate",ServerPlayer.class));
        try (var api = mockStatic(GemsApi.class); var regions = mockStatic(Regions.class)) {
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            var owned = Set.of("wing_01","wing_05","wing_06","wing_14");
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(owned));
            selected = "wing_14";
            var trial = WingTrial.join(p,effects,policy);
            trial.update();
            assertEquals(base,walk.getValue());
            when(server.getTickCount()).thenReturn(1201);
            trial.update();
            trial.update();
            assertEquals(base*1.05,walk.getValue(),1e-8);
            assertEquals(1,walk.getModifiers().size());
            when(server.isPvpAllowed()).thenReturn(true);
            trial.update();
            assertEquals(base,walk.getValue());
            when(server.isPvpAllowed()).thenReturn(false);
            trial.update();
            selected = "wing_06";
            trial.update();
            assertEquals(base,walk.getValue());
            when(server.getTickCount()).thenReturn(1802);
            trial.update();
            assertEquals(1.05,mine.getValue(),1e-8);
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(false);
            trial.update();
            assertEquals(1,mine.getValue());
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            trial.update();
            WingTrial.remove(p);
            assertEquals(1,mine.getValue());
            trial = WingTrial.join(p,effects,policy);
            trial.update();
            assertEquals(1,mine.getValue());
            when(server.getTickCount()).thenReturn(3003);
            trial.update();
            assertEquals(1.05,mine.getValue(),1e-8);
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of()));
            when(server.getTickCount()).thenReturn(3204);
            trial.update();
            assertEquals(1,mine.getValue());
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(owned));
            selected = "wing_01";
            trial.update();
            when(server.getTickCount()).thenReturn(3805);
            trial.update();
            when(p.isSprinting()).thenReturn(true);
            assertEquals(.9f, WingTrial.sprint(p,1f),1e-6);
            when(p.isSprinting()).thenReturn(false);
            selected = "wing_05";
            trial.update();
            when(server.getTickCount()).thenReturn(4406);
            trial.update();
            when(p.isAlive()).thenReturn(true);
            when(p.isHurt()).thenReturn(true);
            when(p.getHealth()).thenReturn(12f);
            when(p.getMaxHealth()).thenReturn(20f);
            var food = new FoodData();
            when(p.getFoodData()).thenReturn(food);
            var level = mock(Level.class);
            var rules = new GameRules();
            when(p.level()).thenReturn(level);
            when(level.getGameRules()).thenReturn(rules);
            assertEquals(1.1f,WingTrial.heal(p,1f),1e-6);
            assertEquals(1f,WingTrial.heal(p,1f));
            selected = "";
            trial.update();
            assertEquals(base,walk.getValue());
            assertEquals(1,mine.getValue());
        } finally { WingTrial.remove(p); }
    }
}
