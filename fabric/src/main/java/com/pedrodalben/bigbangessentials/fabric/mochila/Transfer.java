package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.util.ArrayList;
import java.util.List;

/** 0 = empty, -1 = incompatible, positive = count of the same item and components. */
final class Transfer {
    record Put(int slot, int count) {}

    static List<Put> plan(int amount, int max, int[] counts) {
        if (amount < 1 || amount > max || max > 64) return List.of();
        var result = new ArrayList<Put>();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < counts.length; i++) {
                int count = counts[i];
                if (count < 0 || count >= max || (count == 0) != (pass == 1)) continue;
                int take = Math.min(max - count, amount);
                result.add(new Put(i, count + take));
                amount -= take;
                if (amount == 0) return List.copyOf(result);
            }
        }
        return List.of();
    }
}
