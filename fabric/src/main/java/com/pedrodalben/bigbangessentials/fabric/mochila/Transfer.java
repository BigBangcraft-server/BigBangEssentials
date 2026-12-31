package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/** 0 = empty, -1 = incompatible, positive = count of the same item and components. */
final class Transfer {
    record Withdrawal(int source, int destination) {}

    /** Only empty ordinary slots. Move whole stacks in stable source order. */
    static List<Withdrawal> withdrawal(int size, IntPredicate occupied, IntPredicate free) {
        var moves = new ArrayList<Withdrawal>();
        int destination = 0;
        for (int source = 0; source < size; source++) {
            if (!occupied.test(source)) continue;
            while (destination < 36 && !free.test(destination)) destination++;
            if (destination == 36) break;
            moves.add(new Withdrawal(source, destination++));
        }
        return List.copyOf(moves);
    }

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
