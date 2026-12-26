package com.pedrodalben.bigbangessentials.fabric.mochila;

import com.pedrodalben.bigbangessentials.fabric.accessor.FabricEntityDataAccessor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

/** Both sides of a transaction live in the same vanilla playerdata file. */
final class BagStorage {
    static final int SIZE = 54;
    private static final String KEY = "BackpacksV1";

    private static CompoundTag data(ServerPlayer p) {
        return ((FabricEntityDataAccessor) p).bbEssentials$getPersistentData();
    }

    static void copy(ServerPlayer old, ServerPlayer next, boolean alive) {
        Tag saved = data(old).get(KEY);
        if (saved != null && old.getUUID().equals(next.getUUID())) data(next).put(KEY, saved.copy());
    }

    private static CompoundTag root(ServerPlayer p) {
        Tag saved = data(p).get(KEY);
        if (saved == null) {
            var fresh = new CompoundTag();
            fresh.putUUID("Owner", p.getUUID());
            fresh.put("Order", new ListTag());
            return fresh;
        }
        if (!(saved instanceof CompoundTag tag) || !p.getUUID().equals(tag.getUUID("Owner"))
                || !(tag.get("Order") instanceof ListTag))
            throw new IllegalStateException("Invalid backpack owner or index");
        return tag;
    }

    static BagIndex index(ServerPlayer p, List<String> receipts) throws IOException {
        CompoundTag saved = root(p);
        var ids = new ArrayList<String>();
        for (Tag id : (ListTag) saved.get("Order")) ids.add(id.getAsString());
        var previous = new BagIndex(ids);
        for (String key : saved.getAllKeys()) {
            if (!key.equals("Owner") && !key.equals("Order") && !previous.ids().contains(key))
                throw new IllegalStateException("Orphaned backpack data");
        }
        var index = previous.append(receipts);
        if (!previous.equals(index)) {
            var next = saved.copy();
            var order = new ListTag();
            index.ids().forEach(id -> order.add(StringTag.valueOf(id)));
            next.put("Order", order);
            commit(p, next);
        }
        return index;
    }

    static SimpleContainer read(ServerPlayer p, String id) {
        var bag = new SimpleContainer(SIZE);
        Tag value = root(p).get(id);
        if (value == null) return bag;
        if (!(value instanceof CompoundTag slots)) throw new IllegalStateException("Invalid backpack");
        for (String key : slots.getAllKeys()) {
            int n = Integer.parseInt(key);
            if (n < 0 || n >= SIZE || !Integer.toString(n).equals(key)) throw new IllegalStateException("Invalid slot");
            ItemStack item = ItemStack.parse(p.registryAccess(), slots.get(key)).orElseThrow();
            if (item.isEmpty() || item.getCount() > item.getMaxStackSize() || item.getCount() > 64)
                throw new IllegalStateException("Invalid stack");
            bag.setItem(n, item);
        }
        return bag;
    }

    static void write(ServerPlayer p, String id, SimpleContainer bag) throws IOException {
        var next = root(p).copy();
        var slots = new CompoundTag();
        for (int i = 0; i < SIZE; i++) {
            ItemStack item = bag.getItem(i);
            if (item.isEmpty()) continue;
            Tag encoded = item.save(p.registryAccess());
            if (!ItemStack.matches(item, ItemStack.parse(p.registryAccess(), encoded).orElseThrow()))
                throw new IllegalArgumentException("Item did not round-trip");
            slots.put(Integer.toString(i), encoded);
        }
        if (slots.sizeInBytes() > 512 * 1024) throw new IllegalArgumentException("Backpack payload limit");
        next.put(id, slots);
        commit(p, next);
    }

    private static void commit(ServerPlayer p, CompoundTag next) throws IOException {
        if (!p.server.isSameThread() || p.server.getPlayerList().getPlayer(p.getUUID()) != p
                || !p.containerMenu.getCarried().isEmpty()) throw new IllegalStateException("Stale player");
        var path = p.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(p.getUUID() + ".dat");
        var data = data(p);
        Tag before = data.put(KEY, next);
        try {
            // Same serializer as PlayerDataStorage.save. Do not call its void save method:
            // it catches I/O exceptions, so a failed transfer could be acknowledged.
            CompoundTag player = p.saveWithoutId(new CompoundTag());
            if (!player.contains("Inventory", Tag.TAG_LIST) || !p.getUUID().equals(player.getUUID("UUID"))
                    || !next.equals(player.getCompound("BigBangEssentialsData").get(KEY)))
                throw new IOException("Incomplete player snapshot");
            AtomicPlayerFile.replace(path, tmp -> NbtIo.writeCompressed(player, tmp));
        } catch (RuntimeException | IOException failure) {
            if (before == null) data.remove(KEY);
            else data.put(KEY, before);
            throw failure;
        }
    }
}
