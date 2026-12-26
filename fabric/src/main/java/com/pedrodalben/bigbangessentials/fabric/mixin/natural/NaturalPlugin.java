package com.pedrodalben.bigbangessentials.fabric.mixin.natural;

import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.*;

public final class NaturalPlugin implements IMixinConfigPlugin {
    public boolean shouldApplyMixin(String target, String name) {
        var loader = FabricLoader.getInstance();
        var ids = Arrays.asList(System.getProperty("bigbangessentials.wings.enabled", "").split(","));
        if (System.getProperty("bigbangessentials.wings.trialPlayer", "").isBlank()
                && !ids.contains("wing_02") && !ids.contains("wing_04")) return false;
        var alerts = loader.getModContainer("cobblemon_spawn_alerts");
        if (alerts.isPresent() && !alerts.get().getMetadata().getVersion().getFriendlyString().equals("1.14.0"))
            return false;
        if (name.endsWith("PrivateAlerts") && alerts.isEmpty()) return false;
        return loader.getModContainer("cobblemon").map(c ->
                "1.8.4+1.21.1".equals(c.getMetadata().getVersion().getFriendlyString())).orElse(false);
    }
    public void onLoad(String pkg) {}
    public String getRefMapperConfig() { return null; }
    public void acceptTargets(Set<String> mine, Set<String> others) {}
    public List<String> getMixins() { return null; }
    public void preApply(String target, ClassNode node, String name, IMixinInfo info) {}
    public void postApply(String target, ClassNode node, String name, IMixinInfo info) {}
}
