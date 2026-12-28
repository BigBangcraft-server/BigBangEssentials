package com.pedrodalben.bigbangessentials.economy.gems.shop;

import com.pedrodalben.bigbangessentials.economy.gems.manager.GemsManager;
import com.pedrodalben.bigbangessentials.util.ResourceUtil;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.slf4j.LoggerFactory;

final class StoreOffers {
    private StoreOffers() {}
    record Pack(String id, int gems, int cents) {
        String price() { return String.format(Locale.ROOT,"R$ %d,%02d",cents/100,cents%100); }
    }
    record Config(boolean enabled, int regional, int shiny, int combo, boolean checkout, List<Pack> packs) {
        int cost(String id) { return id.startsWith("combo_") ? combo : id.equals("shiny") ? shiny : regional; }
    }
    record Boost(List<String> row, int price, boolean enabled) {
        String kind() { return row.getFirst(); }
        boolean combo() { return kind().startsWith("combo_"); }
        String title() { return (combo() ? "Combo • " : kind().equals("shiny") ? "✦ " : "Regional • ")+row.get(1); }
        long minutes() { return Math.max(0,(Long.parseLong(row.get(2))-System.currentTimeMillis()+59999)/60000); }
        String blocker() {
            if (minutes()>0) return "Ativo • "+minutes()+" min restantes";
            if (price<=0) return "Preço não configurado";
            if (!enabled) return "Resgates pausados pelo servidor";
            return row.get(3);
        }
        String[] lines() {
            var lines = new ArrayList<String>();

            lines.add(price>0 ? price+" gemas" : "Preço indefinido");
            if (!blocker().isEmpty()) lines.add(blocker());
            lines.add(row.get(7));
            lines.add(row.get(4));
            lines.add(row.get(5));
            if (combo()) lines.add(row.get(8));
            lines.add(row.get(6));
            lines.add("Ativação imediata • Sem ingresso incluso");
            lines.add("Visita com bônus fora do ranking");
            return lines.toArray(String[]::new);
        }
    }

    static Config load() {
        try { return read(defaultFile("safari.properties"),defaultFile("packages.properties")); }
        catch (Exception e) {
            LoggerFactory.getLogger(StoreOffers.class).warn("Ofertas opcionais indisponíveis",e);
            return new Config(false,0,0,0,false,List.of());
        }
    }
    private static synchronized Path defaultFile(String name) throws IOException {
        var path=ResourceUtil.getConfigPath("gem-shop/"+name);
        if (Files.notExists(path)) {
            Files.createDirectories(path.getParent());
            try (var in=StoreOffers.class.getResourceAsStream("/default-config/bigbangessentials/gem-shop/"+name)) {
                if (in!=null) Files.copy(in,path);
            }
        }
        return path;
    }

    private static Properties properties(Path path) throws IOException {
        var props = new Properties();
        if (Files.exists(path)) try (var reader=Files.newBufferedReader(path)) { props.load(reader); }
        return props;
    }
    private static int amount(String value) {
        return value!=null && value.matches("[1-9][0-9]{0,6}") ? Integer.parseInt(value) : 0;
    }
    static Config read(Path boosts, Path packages) throws IOException {
        var b = properties(boosts);
        var p = properties(packages);
        var packs = new ArrayList<Pack>();
        for (int i=1;i<=5;i++) {
            String id="p"+i;
            String[] pair=p.getProperty(id,"").split(",",-1);
            if (pair.length!=2 || amount(pair[0])==0 || amount(pair[1])==0) break;
            var pack=new Pack(id,amount(pair[0]),amount(pair[1]));
            if (!packs.isEmpty()) {
                var prev=packs.getLast();
                if (pack.cents<=prev.cents || (long)pack.cents*prev.gems >= (long)prev.cents*pack.gems) break;
            }
            packs.add(pack);
        }
        return new Config("true".equals(b.getProperty("enabled")),amount(b.getProperty("regional")),
                amount(b.getProperty("shiny")),amount(b.getProperty("combo")),
                (EasyVipWallet.enabled() || Boolean.getBoolean("bigbangessentials.gems.pixSandbox"))
                        && Boolean.toString(EasyVipWallet.enabled()).equals(p.getProperty("enabled"))
                        && Boolean.toString(EasyVipWallet.enabled()).equals(p.getProperty("approved")) && packs.size()==5,
                packs.size()==5 ? List.copyOf(packs) : List.of());
    }

    // Treat an incomplete bridge reply as an unavailable service, never guess a missing rate.
    static boolean displayable(List<String> row) {
        if (row == null || row.size() < 8 || row.stream().anyMatch(Objects::isNull)) return false;
        int count = row.getFirst().startsWith("combo_") ? 9 : 8;
        if (row.size() < count) return false;
        for (int i = 0; i < count; i++) if (i != 3 && row.get(i).isBlank()) return false;
        try { Long.parseLong(row.get(2)); return true; }
        catch (NumberFormatException e) { return false; }
    }

    private static final String SAFARI = "com.bigbangcraft.safari.GemBoosts";
    @SuppressWarnings("unchecked")
    static List<Boost> offers(UUID player, Config config) {
        try {
            var rows=(List<List<String>>)Class.forName(SAFARI).getMethod("offersV1",UUID.class).invoke(null,player);
            if (rows == null || !rows.stream().allMatch(StoreOffers::displayable)) return List.of();
            return rows.stream().map(row -> new Boost(row,config.cost(row.getFirst()),config.enabled())).toList();
        } catch (ClassNotFoundException absent) { return List.of(); }
        catch (ReflectiveOperationException | LinkageError error) {
            LoggerFactory.getLogger(StoreOffers.class).warn("Safári indisponível",error);
            return List.of();
        }
    }

    @SuppressWarnings("unchecked")
    static CompletableFuture<Boolean> purchase(UUID player, Boost quote, Config config) {
        if (!config.enabled() || config.cost(quote.kind())!=quote.price() || !quote.blocker().isEmpty())
            return CompletableFuture.completedFuture(false);
        UUID receipt=UUID.randomUUID();
        Supplier<Boolean> debit=() -> GemShop.debitBoost(GemsManager.getInstance(),player,quote.kind(),receipt,quote.price());
        try {
            return (CompletableFuture<Boolean>)Class.forName(SAFARI)
                    .getMethod("buyV1",UUID.class,List.class,long.class,UUID.class,Supplier.class)
                    .invoke(null,player,quote.row(),(long)quote.price(),receipt,debit);
        } catch (ReflectiveOperationException | LinkageError error) {
            return CompletableFuture.failedFuture(error);
        }
    }
}
