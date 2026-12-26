package com.pedrodalben.bigbangessentials.fabric.mochila;

import com.pedrodalben.bigbangessentials.economy.gems.shop.Wardrobe;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** A missing receipt hides a number but never frees it for a different product. */
record BagIndex(List<String> ids) {
    BagIndex {
        ids = List.copyOf(ids);
        if (!Wardrobe.Category.BAG.products.containsAll(ids) || new HashSet<>(ids).size() != ids.size())
            throw new IllegalArgumentException("Invalid backpack index");
    }

    BagIndex append(List<String> receipts) {
        var result = new ArrayList<>(ids);
        for (String id : receipts) {
            if (Wardrobe.Category.BAG.products.contains(id) && !result.contains(id)) result.add(id);
        }
        return new BagIndex(result);
    }

    List<Integer> visible(List<String> receipts) {
        var numbers = new ArrayList<Integer>();
        for (int i = 0; i < ids.size(); i++) if (receipts.contains(ids.get(i))) numbers.add(i + 1);
        return List.copyOf(numbers);
    }
}
