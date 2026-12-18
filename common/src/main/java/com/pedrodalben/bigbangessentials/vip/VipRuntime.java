package com.pedrodalben.bigbangessentials.vip;

import com.pedrodalben.bigbangessentials.util.Platform;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import net.luckperms.api.LuckPermsProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/** Online plan lookup and one shared ledger per server. */
public final class VipRuntime {
    private static final WeakHashMap<MinecraftServer, VipUsageLedger> LEDGERS = new WeakHashMap<>();
    private VipRuntime() {}

    public static VipBenefitPolicy policy(ServerPlayer player) {
        if (!Platform.isModLoaded("luckperms")) return VipBenefitPolicy.forPlans(false, false, false);
        var api = LuckPermsProvider.get();
        var user = api.getUserManager().getUser(player.getUUID());
        if (user == null) throw new IllegalStateException("LuckPerms user not loaded");
        var options = api.getContextManager().getQueryOptions(user)
            .orElseGet(() -> api.getContextManager().getStaticQueryOptions());
        Set<String> groups = new HashSet<>();
        user.getInheritedGroups(options).forEach(group -> groups.add(group.getName()));
        return policyForGroups(groups);
    }

    static VipBenefitPolicy policyForGroups(Set<String> groups) {
        return VipBenefitPolicy.forPlans(groups.contains("bmc_vip_mare_v1"),
            groups.contains("bmc_vip_farol_v1"), groups.contains("bmc_vip_aurora_v1"));
    }

    public static synchronized VipUsageLedger ledger(MinecraftServer server) {
        return LEDGERS.computeIfAbsent(server, instance -> new VipUsageLedger(
            instance.getWorldPath(LevelResource.ROOT).resolve("data/bigbangessentials/vip-usage"),
            ZoneId.of("America/Sao_Paulo")));
    }

    /** Read-only values for the VIP central. Call from the server thread. */
    public static java.util.Map<String, Long> status(ServerPlayer player) throws java.io.IOException {
        if (player == null || player.getServer() == null || !player.getServer().isSameThread()) {
            throw new IllegalStateException("VIP status requires the server thread");
        }
        return VipStatus.snapshot(ledger(player.getServer()), player.getUUID(), policy(player), java.time.Instant.now());
    }
}
