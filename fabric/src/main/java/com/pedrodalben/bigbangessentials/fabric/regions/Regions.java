package com.pedrodalben.bigbangessentials.fabric.regions;

import com.pedrodalben.bigbangessentials.core.ModuleManager;
import com.pedrodalben.bigbangessentials.core.RegionModule;
import java.nio.file.*;
import java.util.*;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.storage.LevelResource;
import org.slf4j.LoggerFactory;

public final class Regions implements RegionModule {
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("BigBangEssentials/regions");
    private static final ModuleManager MODULES = ModuleManager.getInstance();
    private static Index active = Index.EMPTY;
    private static boolean ftb;
    private static boolean dirty;

    public static void register() {
        MODULES.installRegions(new Regions());
        PayloadTypeRegistry.playS2C().register(Frame.TYPE, Frame.CODEC);
        var loader = FabricLoader.getInstance();
        if (loader.isModLoaded("ftbchunks") && loader.isModLoaded("ftbteams")) {
            try {
                Claims.listen();
                ftb = true;
            } catch (LinkageError | RuntimeException e) {
                LOG.warn("Integração FTB indisponível", e);
            }
        }
        ServerLifecycleEvents.SERVER_STARTED.register(server -> load(server, true));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            active = Index.EMPTY;
            NativeView.reset();
            dirty = false;
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!dirty) return;
            dirty = false;
            try {
                publish(server, resolve(server, active.rules()));
            } catch (RuntimeException | LinkageError ex) {
                // Never retain stale protection on a chunk which has changed owner.
                LOG.error("Claims indisponíveis. Suspendendo seleções FTB até a próxima recarga", ex);
                publish(server, Index.build(active.rules(), rule -> Set.of()));
                MODULES.failed("regions", ex);
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(NativeView::tick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            if (!(entity instanceof ServerPlayer) || !source.is(DamageTypes.FALL)) return true;
            var rule = at(entity);
            return rule == null || !rule.noFall();
        });
    }

    static void changed(UUID team) {
        if (active.rules().stream().anyMatch(r -> team.equals(r.team()))) dirty = true;
    }

    private static Index resolve(MinecraftServer server, List<Selection> rules) {
        for (var rule : rules) {
            if (server.levelKeys().stream().noneMatch(key -> key.location().equals(rule.dimension())))
                throw new IllegalArgumentException(rule.id() + ": dimensão desconhecida");
        }
        return Index.build(rules, rule -> ftb ? Claims.read(rule) : Set.of());
    }

    private static String load(MinecraftServer server, boolean startup) {
        var file = server.getWorldPath(LevelResource.ROOT).resolve("serverconfig/bigbangessentials/regions.yml");
        long start = System.nanoTime();
        if (startup) MODULES.prepare("regions");
        Index next;
        try {
            if (startup && Files.notExists(file)) {
                Files.createDirectories(file.getParent());
                Files.writeString(file, "regions: []\n", StandardOpenOption.CREATE_NEW);
            }
            try (var reader = Files.newBufferedReader(file)) {
                next = resolve(server, Selection.read(reader));
            }
        } catch (Exception | LinkageError ex) {
            if (startup) MODULES.failed("regions", ex);
            LOG.error("regions.yml rejeitado. Configuração anterior mantida", ex);
            return ex instanceof IllegalArgumentException ? ex.getMessage() : "Confira o arquivo e o log do servidor";
        }
        publish(server, next);
        MODULES.started("regions", (System.nanoTime()-start)/1000000);
        LOG.info("Regions: FTB={}, regras={}, chunks={}", ftb, next.rules().size(),
                next.byWorld().values().stream().mapToInt(Map::size).sum());
        if (!ftb && next.rules().stream().anyMatch(r -> r.team()!=null))
            LOG.warn("FTB ausente. Seleções por equipe inativas, inclusive as que têm recorte.");
        return null;
    }

    private static void publish(MinecraftServer server, Index next) {
        var previous = active;
        active = next;
        if (!previous.frame().equals(next.frame())) server.getPlayerList().getPlayers().forEach(Regions::sync);
    }

    private static void sync(ServerPlayer player) {
        if (ServerPlayNetworking.canSend(player, Frame.TYPE)) ServerPlayNetworking.send(player, active.frame());
        else if (!active.frame().chunks().isEmpty()) LOG.debug("Cliente sem suporte a regions/no_push_v1");
    }

    @Override public boolean reload(CommandSourceStack source) {
        var error = load(source.getServer(), false);
        if (error != null) {
            source.sendFailure(Component.literal("regions.yml rejeitado, mantendo regras anteriores. " + error));
            return false;
        }
        source.sendSuccess(() -> Component.literal("Regions recarregado. " + describe(source)), false);
        return true;
    }

    @Override public String describe(CommandSourceStack source) {
        var dim = source.getLevel().dimension().location();
        var pos = new ChunkPos(BlockPos.containing(source.getPosition()));
        var current = active.at(dim, pos.toLong());
        var counts = new HashMap<String,Integer>();
        active.byWorld().values().forEach(map -> map.values().forEach(r -> counts.merge(r.id(),1,Integer::sum)));
        var text = new StringBuilder("FTB=").append(ftb).append(" | ").append(dim).append(' ').append(pos)
                .append(" | times mistos ignorados por visão=").append(NativeView.skippedTeams())
                .append(" | efetiva=").append(current == null ? "nenhuma" : current.id());
        if (source.getEntity() instanceof ServerPlayer player)
            text.append(" | cliente=").append(ServerPlayNetworking.canSend(player, Frame.TYPE));
        for (var r : active.rules()) text.append("\n").append(r.id()).append(" p=").append(r.priority())
                .append(' ').append(r.dimension()).append(r.team()==null ? " manual" : " FTB")
                .append(" chunks=").append(counts.getOrDefault(r.id(),0)).append(" noHunger=").append(r.noHunger())
                .append(" noFall=").append(r.noFall()).append(" noPush=").append(r.noPush()).append(" nativeCollision=").append(r.nativeCollision());
        return text.toString();
    }

    // Reserve a full chunk around the tester so the mining target cannot cross a claim.
    /** Check distant candidate chunks without loading them. Player gates run again at authorization. */
    public static boolean openWingTarget(ServerPlayer player, net.minecraft.core.BlockPos block) {
        try {
            var world = player.serverLevel();
            var pos = new ChunkPos(block);
            if (Conquest.denied(player, block)) return false;
            if (!world.hasChunkAt(block) || !world.getWorldBorder().isWithinBounds(block)
                    || active.at(world.dimension().location(),pos.toLong()) != null
                    || (ftb && Claims.claimed(player,pos.x,pos.z))) return false;
            if (!FabricLoader.getInstance().isModLoaded("bigbangsafari")) return true;
            return SafariArea.open(world,net.minecraft.world.phys.Vec3.atBottomCenterOf(block));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    static boolean openForDecay(net.minecraft.server.level.ServerLevel world, BlockPos block) {
        try {
            var loader = FabricLoader.getInstance();
            var pos = new ChunkPos(block);
            if (!MODULES.isRunning("regions") || dirty
                    || active.at(world.dimension().location(), pos.toLong()) != null
                    || (!ftb && (loader.isModLoaded("ftbchunks") || active.rules().stream().anyMatch(r -> r.team() != null)))
                    || (ftb && Claims.claimed(world, pos.x, pos.z))) return false;
            var gyms = loader.getModContainer("bigbanggyms");
            if (gyms.isPresent()) {
                var version = gyms.get().getMetadata().getVersion().getFriendlyString();
                if (!"0.5.4".equals(version) && (!"0.5.5".equals(version)
                        || !Boolean.FALSE.equals(Conquest.Api.BLOCK.invoke(null, world, block)))) return false;
            }
            return !loader.isModLoaded("bigbangsafari")
                    || SafariArea.open(world, net.minecraft.world.phys.Vec3.atBottomCenterOf(block));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    private static final class SafariArea {
        static final java.lang.reflect.Field ACTIVE;
        static final java.lang.reflect.Method INSIDE;
        static {
            try {
                var api = Class.forName("com.bigbangcraft.safari.BigBangSafari");
                ACTIVE = api.getDeclaredField("active");
                INSIDE = api.getDeclaredMethod("protectedArea",net.minecraft.world.level.Level.class,
                        net.minecraft.world.phys.Vec3.class);
                ACTIVE.setAccessible(true);
                INSIDE.setAccessible(true);
            } catch (ReflectiveOperationException e) { throw new ExceptionInInitializerError(e); }
        }
        static boolean open(net.minecraft.server.level.ServerLevel world, net.minecraft.world.phys.Vec3 point)
                throws ReflectiveOperationException {
            Object service = ACTIVE.get(null);
            return service != null && Boolean.FALSE.equals(INSIDE.invoke(service,world,point));
        }
    }

    private static final class Conquest {
        static boolean denied(ServerPlayer player, net.minecraft.core.BlockPos block) {
            try {
                var mod = FabricLoader.getInstance().getModContainer("bigbanggyms");
                if (mod.isEmpty()) return false;
                String version = mod.get().getMetadata().getVersion().getFriendlyString();
                if ("0.5.4".equals(version)) return false;
                if (!"0.5.5".equals(version) && !"0.5.12".equals(version)) return true;
                return !Boolean.FALSE.equals(Api.PLAYER.invoke(null, player))
                        || block != null && !Boolean.FALSE.equals(Api.BLOCK.invoke(null, player.serverLevel(), block));
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                return true;
            }
        }
        private static final class Api {
            static final java.lang.reflect.Method PLAYER, BLOCK;
            static {
                try {
                    var hooks = Class.forName("com.bigbangcraft.gyms.Hooks");
                    PLAYER = hooks.getMethod("conquestVeto", ServerPlayer.class);
                    BLOCK = hooks.getMethod("conquestBlockVeto", net.minecraft.world.level.Level.class,
                            net.minecraft.core.BlockPos.class);
                    for (var method : new java.lang.reflect.Method[]{PLAYER, BLOCK})
                        if (method.getReturnType()!=boolean.class || !java.lang.reflect.Modifier.isStatic(method.getModifiers()))
                            throw new NoSuchMethodException(method.getName());
                } catch (ReflectiveOperationException e) {
                    throw new ExceptionInInitializerError(e);
                }
            }
        }
    }

    public static boolean openForWingLab(ServerPlayer player) {
        if (Conquest.denied(player, null)) return false;
        if (!MODULES.isRunning("regions") || dirty || FabricLoader.getInstance().isModLoaded("bigbangregions")
                || (!ftb && (FabricLoader.getInstance().isModLoaded("ftbchunks")
                || active.rules().stream().anyMatch(rule -> rule.team() != null)))) return false;
        var pos = player.chunkPosition();
        for (int x = pos.x - 1; x <= pos.x + 1; x++) {
            for (int z = pos.z - 1; z <= pos.z + 1; z++) {
                if (active.at(player.level().dimension().location(), ChunkPos.asLong(x,z)) != null
                        || (ftb && Claims.claimed(player, x, z))) return false;
            }
        }
        return true;
    }

    static Selection at(Entity entity) {
        return active.at(entity.level().dimension().location(), entity.chunkPosition().toLong());
    }

    public static boolean noHunger(Player player) {
        if (!(player instanceof ServerPlayer)) return false;
        var rule = at(player);
        return rule != null && rule.noHunger();
    }

    public static boolean preventHook(FishingHook hook, Entity target) {
        return target instanceof ServerPlayer && hook.getPlayerOwner() instanceof ServerPlayer owner
                && owner.level() == hook.level() && noPush(owner, target);
    }

    public static boolean releaseHook(FishingHook hook) {
        if (!preventHook(hook, hook.getHookedIn())) return false;
        hook.discard();
        return true;
    }

    public static boolean noPush(Entity a, Entity b) {
        if (!(a instanceof Player && b instanceof Player) || a.level() != b.level()) return false;
        var left = at(a);
        var right = at(b);
        return left != null && left.noPush() || right != null && right.noPush();
    }
}
