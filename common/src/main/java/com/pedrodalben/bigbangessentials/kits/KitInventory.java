package com.pedrodalben.bigbangessentials.kits;

import java.util.List;
import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;

/** Simulate only the main inventory, including hotbar. Never mutate an input stack. */
final class KitInventory {
    private KitInventory() {}

    static List<ItemStack> plan(List<ItemStack> current, List<ItemStack> rewards, int limit) {
        List<ItemStack> slots = new ArrayList<>(current);
        for (ItemStack item : rewards) {
            if (item.isEmpty()) return null;
            int remaining = item.getCount();
            int max = Math.min(limit, item.getMaxStackSize());
            for (int i = 0; i < slots.size() && remaining > 0; i++) {
                ItemStack existing = slots.get(i);
                if (existing.isEmpty() || !ItemStack.isSameItemSameComponents(existing, item)) continue;
                int add = Math.min(max - existing.getCount(), remaining);
                if (add > 0) {
                    slots.set(i, existing.copyWithCount(existing.getCount() + add));
                    remaining -= add;
                }
            }
            for (int i = 0; i < slots.size() && remaining > 0; i++) {
                if (!slots.get(i).isEmpty()) continue;
                int add = Math.min(max, remaining);
                slots.set(i, item.copyWithCount(add));
                remaining -= add;
            }
            if (remaining != 0) return null;
        }
        return slots;
    }
}
