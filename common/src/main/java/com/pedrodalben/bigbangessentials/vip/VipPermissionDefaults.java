package com.pedrodalben.bigbangessentials.vip;

import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.Set;

/** Optional server policy: only an undefined LuckPerms result is affected. */
public final class VipPermissionDefaults {
    private static final Set<String> VIP_DEFAULTS = Set.of("bigbangessentials.teleport.back",
        "bigbangessentials.crafting", "bigbangessentials.anvil", "bigbangessentials.stonecutting",
        "bigbangessentials.smithing", "bigbangessentials.grindstone");
    private VipPermissionDefaults() {}

    public static boolean denied(JsonObject config, String permission) {
        if (permission == null || !VIP_DEFAULTS.contains(permission.toLowerCase(Locale.ROOT)) || config == null
            || !config.has("permissions") || !config.get("permissions").isJsonObject()) return false;
        var section = config.getAsJsonObject("permissions");
        if (!section.has("restrictVipDefaults")) return false;
        var value = section.get("restrictVipDefaults");
        // A malformed, explicitly configured policy cannot silently grant the VIP defaults.
        return !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean() || value.getAsBoolean();
    }
}
