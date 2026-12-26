package com.pedrodalben.bigbangessentials.fabric.mochila;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

public final class Checks {
    public static void main(String[] args) throws Exception {
        var empty = new BagIndex(List.of());
        var a = "mochila_orbita";
        var b = "mochila_raio";
        var c = "mochila_polar";
        var first = empty.append(List.of(a, a, "head_gala", "mochila_falsa"));
        assert first.visible(List.of(a)).equals(List.of(1));
        assert empty.visible(List.of(a)).isEmpty();
        var two = first.append(List.of(b,a));
        assert two.ids().equals(List.of(a,b));
        assert two.visible(List.of(b)).equals(List.of(2));
        assert two.visible(List.of()).isEmpty();
        var three = two.append(List.of(b,c));
        assert three.ids().equals(List.of(a,b,c));
        assert three.visible(List.of(c,a)).equals(List.of(1,3));
        try { new BagIndex(List.of(a,a)); throw new AssertionError(); } catch (IllegalArgumentException expected) {}
        var all = empty.append(com.pedrodalben.bigbangessentials.economy.gems.shop.Wardrobe.Category.BAG.products.stream().sorted().toList());
        assert all.ids().size() == 12;
        assert Transfer.plan(65,64,new int[54]).isEmpty();
        assert Transfer.plan(0,64,new int[54]).isEmpty();
        assert Transfer.plan(1,64,new int[]{64,-1}).isEmpty();
        assert Transfer.plan(10,64,new int[]{60,60,-1}).isEmpty();
        assert Transfer.plan(10,64,new int[]{0,60,-1}).equals(List.of(new Transfer.Put(1,64),new Transfer.Put(0,6)));
        var random = new Random(25);
        for (int n=0; n<50000; n++) {
            int limit = new int[]{1,16,64}[n%3];
            int qty = 1 + random.nextInt(limit);
            int[] counts = new int[n%2==0 ? 54 : 36];
            int space = 0;
            for (int i=0; i<counts.length; i++) {
                counts[i] = random.nextInt(10)<n%10 ? -1 : random.nextInt(limit+1);
                if (counts[i]>=0) space+=limit-counts[i];
            }
            int before=Arrays.stream(counts).sum();
            var plan = Transfer.plan(qty,limit,counts);
            assert plan.isEmpty() == (qty > space);
            for (var put : plan) {
                assert counts[put.slot()] >= 0 && put.count()>counts[put.slot()] && put.count()<=limit;
                counts[put.slot()]=put.count();
            }
            assert Arrays.stream(counts).sum()-before == (qty > space ? 0 : qty);
        }
        var dir=Files.createTempDirectory("bbe-backpack-test-");
        var file=dir.resolve("player.dat");
        try {
            Files.writeString(file,"inv=64 bag=0");
            try {
                AtomicPlayerFile.replace(file,tmp -> {
                    Files.writeString(tmp,"inv=0 bag=");
                    throw new IOException("simulated interrupted write");
                });
                throw new AssertionError();
            } catch (IOException expected) { assert expected.getMessage().startsWith("simulated"); }
            assert Files.readString(file).equals("inv=64 bag=0");
            AtomicPlayerFile.replace(file,tmp -> Files.writeString(tmp,"inv=0 bag=64"));
            assert Files.readString(file).equals("inv=0 bag=64");
            try (var files=Files.list(dir)) { assert files.count()==1; }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
        System.out.println("PASS 12 IDs, revoke/regrant, 50000 transfers, abort and atomic replacement");
    }
}
