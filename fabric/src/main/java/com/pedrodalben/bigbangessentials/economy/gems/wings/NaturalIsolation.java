package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** The tag follows the wild entity only. Private trials never serialize it into a shared world. */
public final class NaturalIsolation {
    private static final String PREFIX = "bbe.wild.v1.";
    private static final double BUFFER = 160 * 160;

    static boolean alone(ServerPlayer player) {
        return player.serverLevel().players().stream()
                .noneMatch(other -> other != player && other.distanceToSqr(player) <= BUFFER);
    }

    static void mark(Entity entity, UUID owner, String wing) {
        if (!entity.addTag(PREFIX + owner + "." + wing)) entity.discard();
    }

    public static boolean restricted(Entity entity, Entity viewer) {
        for (String tag : entity.getTags()) {
            if (tag.startsWith(PREFIX) && (!(viewer instanceof ServerPlayer)
                    || !tag.startsWith(PREFIX + viewer.getUUID() + "."))) return true;
        }
        return false;
    }

    public static void check(Entity entity) {
        if (!restricted(entity, null) || entity.level().isClientSide()) return;
        for (var player : entity.level().players()) {
            if (player instanceof ServerPlayer owner && !restricted(entity, owner)
                    && owner.distanceToSqr(entity) <= BUFFER && alone(owner)
                    && WingTrial.natural(owner) != null && WingTrial.validEncounter(owner, entity)) return;
        }
        entity.discard();
    }

    static boolean matches(Entity entity, ServerPlayer player, String wing) {
        return entity.getTags().contains(PREFIX + player.getUUID() + "." + wing);
    }
}
