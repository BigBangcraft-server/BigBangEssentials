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

    @Test void galleryOnlyDisplaysPublishedEffects() throws Exception {
        var props = new Properties();
        try (var in = getClass().getResourceAsStream("/wing-lab.properties")) { props.load(in); }
        var policy = new WingBenefits(props, Set.of("wing_03", "wing_07","wing_13"));
        try {
            WingBenefits.catalog(Optional.of(policy));
            assertTrue(WingBenefits.publishedBadge("wing_01").isEmpty());
            assertTrue(WingBenefits.publishedBadge("wing_03").orElseThrow().contains("5% espera na pesca"));
            assertTrue(WingBenefits.publishedBadge("wing_07").orElseThrow().contains("10% natação"));
            assertTrue(WingBenefits.publishedPreview("wing_13").orElseThrow().summary().contains("255"));
        } finally {
            WingBenefits.catalog(Optional.empty());
        }
    }

    @Test void publicOffersRequireAnExplicitPersonalId() throws Exception {
        var props = new Properties();
        try (var in = getClass().getResourceAsStream("/wing-lab.properties")) { props.load(in); }
        var off = new WingBenefits(props);
        var visible = new WingBenefits(props,Set.of("wing_02","wing_04","wing_14"));
        for (int i = 1; i <= 15; i++) {
            var id = String.format(java.util.Locale.ROOT,"wing_%02d",i);
            assertFalse(off.preview(id).orElseThrow().enabled());
            assertEquals(i == 14, visible.preview(id).orElseThrow().enabled());
        }
    }

    @Test void approvedBandsAndLowerOverrides() throws Exception {
        var props = new Properties();
        try (var in = getClass().getResourceAsStream("/wing-lab.properties")) { props.load(in); }
        props.setProperty("simulation","true");
        props.setProperty("naturalBands","jade32-eclipse64");
        var ids = Set.of("wing_02","wing_04");
        var policy = new WingBenefits(props,ids);
        assertTrue(policy.preview("wing_02").orElseThrow().summary().contains("16–32"));
        assertTrue(policy.preview("wing_04").orElseThrow().summary().contains("16–64"));
        assertTrue(policy.preview("wing_04").orElseThrow().enabled());
        props.setProperty("jadeMax","24");
        props.setProperty("eclipseMax","40");
        var lower = new WingBenefits(props,ids);
        assertTrue(lower.inArea(WingBenefits.Effect.LOCAL_SPAWN,576));
        assertFalse(lower.inArea(WingBenefits.Effect.LOCAL_SPAWN,577));
        assertFalse(lower.inArea(WingBenefits.Effect.LOCAL_SHINY,1601));
        assertFalse(lower.inArea(WingBenefits.Effect.LOCAL_SHINY,255));
        var weights = LocalWeights.adjust(Map.of(15,1f,24,2f,25,2f), x -> x*x, (d,b) -> b*1.1,24);
        assertEquals(2.2f,weights.get(24),1e-5);
        assertEquals(1f,weights.get(15));
        props.setProperty("jadeMax","33");
        assertThrows(IllegalArgumentException.class, () -> new WingBenefits(props,ids));
    }

    @Test void filterOnlyNarrowsLiveSelection() throws Exception {
        var lookup = WingTrialTest.class.getMethod("candidate",ServerPlayer.class);
        String ids = "wing_01,wing_03,wing_05,wing_06,wing_07,wing_08,wing_09,wing_10,wing_11,wing_12,wing_13,wing_14,wing_15";
        var personal = new WingServerEffects(lookup, ids);
        var none = new WingServerEffects(lookup, "");
        var original = new WingServerEffects(lookup, null);
        for (int n = 1; n <= 15; n++) {
            selected = String.format(Locale.ROOT, "wing_%02d", n);
            assertEquals(n == 2 || n == 4 ? "" : selected, personal.selected(null));
            assertEquals("", none.selected(null));
            assertEquals(selected, original.selected(null));
        }
        selected = "";
        assertEquals("", personal.selected(null));
        for (String bad : List.of("wing_01,", "wing_00", "wing_16", "wing_01,wing_01", "*"))
            assertThrows(IllegalArgumentException.class, () -> new WingServerEffects(lookup,bad));
    }

    @Test void rankingRequiresExclusion(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var file = dir.resolve("ranking.json");
        String id = UUID.randomUUID().toString();
        assertFalse(WingTrial.excluded(file,id));
        java.nio.file.Files.writeString(file,"{}");
        assertFalse(WingTrial.excluded(file,id));
        java.nio.file.Files.writeString(file,"{\"excluded\":[\"" + id + "\"]}");
        assertTrue(WingTrial.excluded(file,id));
        assertFalse(WingTrial.excluded(file,UUID.randomUUID().toString()));
    }

    @Test void remainingEventGates() throws Exception {
        var server = mock(MinecraftServer.class);
        var p = mock(ServerPlayer.class);
        var field = ServerPlayer.class.getDeclaredField("server");
        field.setAccessible(true);
        field.set(p,server);
        var id = UUID.randomUUID();
        when(p.getUUID()).thenReturn(id);
        when(server.isSameThread()).thenReturn(true);
        when(server.getPlayerCount()).thenReturn(1);
        doAnswer(call -> { ((Runnable)call.getArgument(0)).run(); return null; }).when(server).execute(any(Runnable.class));
        var random = mock(net.minecraft.util.RandomSource.class);
        when(p.getRandom()).thenReturn(random);
        when(random.nextDouble()).thenReturn(.049);
        var water = new AttributeInstance(Attributes.WATER_MOVEMENT_EFFICIENCY, a -> {});
        when(p.getAttribute(Attributes.WATER_MOVEMENT_EFFICIENCY)).thenReturn(water);
        when(p.getAttributeValue(Attributes.MOVEMENT_SPEED)).thenReturn(.13);
        when(p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.FEET)).thenReturn(ItemStack.EMPTY);
        var inventory = new net.minecraft.world.entity.player.Inventory(p);
        when(p.getInventory()).thenReturn(inventory);
        when(p.position()).thenReturn(net.minecraft.world.phys.Vec3.ZERO);
        var config = new Properties();
        try (var stream = getClass().getResourceAsStream("/wing-lab.properties")) { config.load(stream); }
        config.setProperty("simulation","true");
        var policy = new WingBenefits(config);
        var effects = new WingServerEffects(WingTrialTest.class.getMethod("candidate",ServerPlayer.class));
        int clock = 0;
        try (var api = mockStatic(GemsApi.class); var regions = mockStatic(Regions.class)) {
            regions.when(() -> Regions.openForWingLab(p)).thenReturn(true);
            for (int index : List.of(3,7,8,9,10,11,12,13,15)) {
                String key = String.format(Locale.ROOT,"wing_%02d",index);
                var trigger = WingBenefits.Effect.valueOf(config.getProperty(key).split(",")[0]);
                selected = key;
                when(server.getTickCount()).thenReturn(clock);
                api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of()));
                var trial = WingTrial.join(p,effects,policy);
                trial.update();
                clock += 1201;
                when(server.getTickCount()).thenReturn(clock);
                trial.update();
                assertTrue(WingTrial.take(p,trigger).isEmpty(),key);
                api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of(key)));
                clock += 201;
                when(server.getTickCount()).thenReturn(clock);
                when(p.isSwimming()).thenReturn(index == 7);
                when(p.isSprinting()).thenReturn(index == 7);
                when(p.isInWater()).thenReturn(index == 7);
                trial.update();
                assertTrue(WingTrial.eligible(p,key),key);
                assertTrue(WingTrial.take(p,WingBenefits.Effect.WALK_SPEED).isEmpty(),key);
                switch (index) {
                    case 3 -> {
                        var hook = mock(net.minecraft.world.entity.projectile.FishingHook.class);
                        doReturn(net.minecraft.world.entity.EntityType.FISHING_BOBBER).when(hook).getType();
                        when(hook.getPlayerOwner()).thenReturn(p);
                        p.fishing = hook;
                        assertEquals(190,WingActions.fishing(hook,200));
                        p.fishing = null;
                        assertEquals(200,WingActions.fishing(hook,200));
                    }
                    case 7 -> {
                        double k = water.getValue()/2;
                        assertEquals(.22,(.02 + .11*k)/(.1 + .354*k),1e-6);
                        trial.update();
                        assertEquals(1,water.getModifiers().size());
                    }
                    case 8 -> {
                        when(p.isFallFlying()).thenReturn(true);
                        var stack = new ItemStack(Items.FIREWORK_ROCKET);
                        stack.set(net.minecraft.core.component.DataComponents.FIREWORKS,
                                new net.minecraft.world.item.component.Fireworks(1,List.of()));
                        assertTrue(WingActions.saveRocket(p,stack));
                        assertFalse(WingActions.saveRocket(p,stack));
                        when(p.isFallFlying()).thenReturn(false);
                    }
                    case 9 -> assertEquals(22,WingTrial.scalar(p,trigger,20),1e-8);
                    case 10,12 -> {
                        assertTrue(WingTrial.roll(p,trigger));
                        assertFalse(WingTrial.roll(p,trigger));
                    }
                    case 11 -> {
                        assertEquals(9,WingActions.fall(p,10));
                        assertEquals(10,WingActions.fall(p,10));
                    }
                    case 13,15 -> assertEquals(105,WingTrial.scalar(p,trigger,100),1e-8);
                    default -> fail(key);
                }
                selected = "";
                trial.update();
                assertTrue(WingTrial.take(p,trigger).isEmpty(),key);
                assertEquals(0,water.getValue());
                WingTrial.remove(p);
                assertFalse(WingTrial.eligible(p,key));
            }
        } finally { WingTrial.remove(p); }
    }

    @Test void receiptDeadlineAndLateRead() throws Exception {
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
            var delayed = new CompletableFuture<Set<String>>();
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(delayed);
            when(server.getTickCount()).thenReturn(1203);
            trial.update();
            assertTrue(WingTrial.eligible(p,selected));
            when(server.getTickCount()).thenReturn(1205);
            assertFalse(WingTrial.eligible(p,selected));
            trial.update();
            assertEquals(base,walk.getValue());
            when(server.getTickCount()).thenReturn(1207);
            delayed.complete(owned);
            assertFalse(WingTrial.eligible(p,selected));
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(owned));
            when(server.getTickCount()).thenReturn(1228);
            trial.update();
            assertTrue(WingTrial.eligible(p,selected));
            var proofStart = WingTrial.class.getDeclaredField("proofStart");
            proofStart.setAccessible(true);
            proofStart.setLong(trial,System.nanoTime()-201_000_000L);
            assertFalse(WingTrial.eligible(p,selected));
            trial.update();
            assertEquals(base,walk.getValue());
            when(server.getTickCount()).thenReturn(1230);
            trial.update();
            assertTrue(WingTrial.eligible(p,selected));
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of()));
            when(server.getTickCount()).thenReturn(1232);
            trial.update();
            assertFalse(WingTrial.eligible(p,selected));
            assertEquals(base,walk.getValue());
        } finally { WingTrial.remove(p); }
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
            api.when(() -> GemsApi.wingsAsync(id)).thenReturn(CompletableFuture.completedFuture(Set.of("wing_07")));
            selected = "wing_07";
            trial.update();
            when(server.getTickCount()).thenReturn(5800);
            trial.update();
            assertTrue(WingTrial.eligible(p,"wing_07"));
            when(p.isInWater()).thenReturn(true);
            selected = "";
            when(server.getTickCount()).thenReturn(5804);
            trial.update();
            assertFalse(WingTrial.eligible(p,"wing_07"));
            selected = "wing_07";
            when(p.isSwimming()).thenReturn(true);
            when(server.getTickCount()).thenReturn(5805);
            assertFalse(WingTrial.eligible(p,"wing_07"));
            trial.update();
            assertTrue(WingTrial.eligible(p,"wing_07"));
            selected = "";
            when(p.isSwimming()).thenReturn(false);
            when(server.getTickCount()).thenReturn(5846);
            trial.update();
            selected = "wing_07";
            trial.update();
            assertFalse(WingTrial.eligible(p,"wing_07"));
            selected = "";
            trial.update();
            assertEquals(base,walk.getValue());
            assertEquals(1,mine.getValue());
        } finally { WingTrial.remove(p); }
    }
}
