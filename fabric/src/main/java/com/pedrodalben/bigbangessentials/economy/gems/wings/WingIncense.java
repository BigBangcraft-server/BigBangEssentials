package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

/** Addons Vitrine.2 installs an influence even when no incense is active.
 * Only allow the verified idle adapter. An unknown implementation always vetoes. */
final class WingIncense {
    private static final String TYPE = "com.pedrodalben.bigminecraftaddons.item.FieldTools";
    private record Reader(Field player, Field incense, Method expires) {}
    private static final ClassValue<Reader> access = new ClassValue<>() {
        @Override protected Reader computeValue(Class<?> type) {
            try {
                var player = type.getDeclaredField("val$player");
                var incense = type.getEnclosingClass().getDeclaredField("INCENSE");
                var expires = Class.forName(TYPE+"$Incense",false,type.getClassLoader()).getDeclaredMethod("expires");
                player.setAccessible(true);
                incense.setAccessible(true);
                expires.setAccessible(true);
                return new Reader(player,incense,expires);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return null;
            }
        }
    };

    static boolean idle(Object influence, UUID owner) {
        if (influence == null || !influence.getClass().getName().equals(TYPE+"$1")) return false;
        try {
            var reader = access.get(influence.getClass());
            if (reader == null || !owner.equals(reader.player.get(influence))) return false;
            Object active = ((Map<?,?>)reader.incense.get(null)).get(owner);
            return active == null || (long)reader.expires.invoke(active) <= System.currentTimeMillis();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return false;
        }
    }
}
