package com.pedrodalben.bigbangessentials.vip;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class VipPermissionDefaultsTest {
    @Test void configuredPolicyOnlyDeniesTheSixOtherwisePublicVipDefaults() {
        var enabled = JsonParser.parseString("{\"permissions\":{\"restrictVipDefaults\":true}}").getAsJsonObject();
        var disabled = JsonParser.parseString("{\"permissions\":{\"restrictVipDefaults\":false}}").getAsJsonObject();
        var malformed = JsonParser.parseString("{\"permissions\":{\"restrictVipDefaults\":\"yes\"}}").getAsJsonObject();
        for (String permission : new String[] {"bigbangessentials.teleport.back", "bigbangessentials.crafting",
                "bigbangessentials.anvil", "bigbangessentials.stonecutting", "bigbangessentials.smithing", "bigbangessentials.grindstone"}) {
            assertTrue(VipPermissionDefaults.denied(enabled, permission));
            assertTrue(VipPermissionDefaults.denied(malformed, permission));
            assertFalse(VipPermissionDefaults.denied(disabled, permission));
        }
        assertFalse(VipPermissionDefaults.denied(enabled, "bigbangessentials.teleport.home"));
        assertFalse(VipPermissionDefaults.denied(new com.google.gson.JsonObject(), "bigbangessentials.crafting"));
    }
}
