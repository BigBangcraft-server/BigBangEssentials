package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.nio.file.*;
import java.util.*;

class WingLabTest {
    static final UUID player = UUID.randomUUID();
    static final Set<WingBenefits.Check> safe = EnumSet.allOf(WingBenefits.Check.class);
    static final Set<String> receipts = Set.of("wing_02","wing_04","wing_05");
    static final WingBenefits.Cursor initial = new WingBenefits.Cursor(player, 0, 0);
    static WingBenefits.Session session(String id) {
        return new WingBenefits.Session(player, 1, id, receipts, safe, 30);
    }
    static WingBenefits.Attempt event(double d2, int people, UUID source, boolean exclusive, boolean natural,
                                 boolean original, boolean cap, long sequence, double p) {
        return new WingBenefits.Attempt(source,1,sequence,natural,exclusive,true,true,original,cap,people,d2,p);
    }
    static WingBenefits.Attempt ok(long seq) {
        return event(100,1,player,true,true,true,true,seq,0.01);
    }
    public static void main(String[] args) throws Exception {
        if (!WingLabTest.class.desiredAssertionStatus()) throw new AssertionError("Use -ea");
        var config = new Properties();
        try (var reader = Files.newBufferedReader(Path.of("test.properties"))) { config.load(reader); }
        var spawn = WingBenefits.Effect.LOCAL_SPAWN;
        var shiny = WingBenefits.Effect.LOCAL_SHINY;
        var heal = WingBenefits.Effect.REST_REGEN;
        var owner = session("wing_02");
        assert new WingBenefits(config).simulate(owner,spawn,initial,1,1,ok(1)).isEmpty();
        config.setProperty("simulation","true");
        var lab = new WingBenefits(config);
        for (int i=1;i<=15;i++) assert !lab.preview(String.format(Locale.ROOT,"wing_%02d",i)).orElseThrow().enabled();
        for (String id : List.of("basic","","wing_01","wing_16"))
            assert lab.simulate(session(id),WingBenefits.Effect.HUNGER_SAVING,initial,1,1,null).isEmpty();
        for (var check : WingBenefits.Check.values()) {
            var partial = EnumSet.copyOf(safe);
            partial.remove(check);
            var veto = new WingBenefits.Session(player,1,"wing_05",receipts,partial,30);
            assert lab.simulate(veto,heal,initial,1,1,null).isEmpty() : check;
        }
        assert lab.simulate(new WingBenefits.Session(player,1,"wing_05",receipts,safe,29),heal,initial,1,1,null).isEmpty();
        assert lab.simulate(session("wing_05"),heal,initial,1,1,null).isPresent();
        for (var bad : List.of(event(100.01,1,player,true,true,true,true,1,.1),
                event(1,2,player,true,true,true,true,1,.1),event(1,1,UUID.randomUUID(),true,true,true,true,1,.1),
                event(1,1,player,false,true,true,true,1,.1),event(1,1,player,true,false,true,true,1,.1),
                event(1,1,player,true,true,false,true,1,.1),event(1,1,player,true,true,true,false,1,.1),
                event(1,1,player,true,true,true,true,1,Double.NaN),ok(2)))
            assert lab.simulate(owner,spawn,initial,1,1,bad).isEmpty();
        var first = lab.simulate(owner,spawn,initial,1,1,ok(1)).orElseThrow();
        assert Math.abs(first.probability().orElseThrow()-.011)<1e-12;
        var saved = first.next();
        var file = Files.createTempFile("wing-cursor", ".txt");
        Files.writeString(file,saved.encode());
        var restored = WingBenefits.Cursor.decode(Files.readString(file));
        assert restored.equals(saved);
        Files.delete(file);
        var switched = session("wing_04");
        assert lab.simulate(switched,spawn,restored,61,2,ok(2)).isEmpty();
        assert lab.simulate(switched,shiny,restored,60,2,ok(2)).isEmpty();
        assert lab.simulate(switched,shiny,restored,61,1,ok(1)).isEmpty();
        var newer = new WingBenefits.Session(player,2,"wing_04",receipts,safe,30);
        assert lab.simulate(newer,shiny,restored,61,2,ok(2)).isEmpty();
        assert lab.simulate(switched,shiny,restored,61,2,event(1,1,player,true,true,true,true,2,.99))
                .orElseThrow().probability().orElseThrow()==1;
        assert WingBenefits.storefront("wing_02","original").equals("original");
        assert WingBenefits.description(lab.preview("wing_02"),"original").equals("original");
        assert WingBenefits.description(Optional.of(new WingBenefits.Preview("Teste",30,true)),"item").contains("30 s");
        for (int i=1; i<=15; i++) {
            String id = String.format(Locale.ROOT,"wing_%02d",i);
            var e = WingBenefits.Effect.valueOf(config.getProperty(id).split(",")[0]);
            var current = new WingBenefits.Session(player,1,id,Set.of(id),safe,30);
            var decision = lab.simulate(current,e,initial,1,1,e.local()?ok(1):null).orElseThrow();
            switch(e) {
                case HARVEST, ROCKET_SAVING, BALL_SAVING -> {
                    assert decision.grantOne(.0499);
                    assert !decision.grantOne(.05);
                }
                case LOCAL_SPAWN, LOCAL_SHINY -> { assert Math.abs(decision.probability().orElseThrow()-.011)<1e-12; }
                case REST_REGEN -> { assert decision.adjusted(20)==21 && decision.adjusted(1)==1.1; }
                case FEATHER_FALL -> { assert decision.adjusted(40)==38 && decision.adjusted(10)==9; }
                case HUNGER_SAVING -> { assert decision.adjusted(100)==90; }
                case FISH_WAIT_SAVING -> { assert decision.adjusted(100)==95; }
                case EGG_PROGRESS, SWIM_SPEED -> { assert Math.abs(decision.adjusted(100)-110)<1e-9; }
                default -> { assert decision.adjusted(100)==105; }
            }
        }
        config.setProperty("radius","9");
        assert new WingBenefits(config).simulate(owner,spawn,initial,1,1,ok(1)).isEmpty();
        config.setProperty("wing_04","LOCAL_SHINY,11,30");
        try { new WingBenefits(config); throw new AssertionError(); } catch (IllegalArgumentException expected) {}
        System.out.println("WingLab OK: 15 previews, " + safe.size() + " vetoes, receipts, switch, replay, radius, caps");
    }
}
