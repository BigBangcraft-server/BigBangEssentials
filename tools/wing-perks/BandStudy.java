package com.pedrodalben.bigbangessentials.economy.gems.wings;

import java.nio.file.*;
import java.util.*;
import static com.pedrodalben.bigbangessentials.economy.gems.wings.WingBenefits.*;

/** Offline shadow policy. No mixins, packets, spawns, RNG or changes to the catalog. */
final class BandStudy {
    enum Mode { OFF, JADE, ECLIPSE, JOURNAL }
    record Config(Mode mode, int radius) {
        Config {
            if (mode == Mode.OFF ? radius != 10 : radius != 32 && radius != 64)
                throw new IllegalArgumentException("OFF 10, or a candidate with 32 or 64");
        }
        boolean contains(double d2) { return mode != Mode.OFF && d2>=256 && d2<=radius*radius; }
    }

    // The evidence must come from the server. A client cannot attest any of these fields.
    record Proof(Session session, Attempt attempt, long receiptExpiry, double nearestOtherSquared,
                 boolean rankingExcluded, boolean targetAndAreaVerified) {}
    record Outcome(double probability, Cursor cursor, int personalTenths) {}

    // Leave all sub-16 positions intact. Only farther positions may contribute mass.
    static double jadeDelta(double band, double farther) {
        if (!(band>0 && farther>0 && farther<=1-band+1e-12)) return 0;
        return farther>=band*.10 ? band*.10 : 0;
    }

    static Outcome evaluate(Config c, Proof proof, Cursor cursor, long now, double farther) {
        var a = proof.attempt;
        var s = proof.session;
        double base = a.baseProbability();
        var unchanged = new Outcome(base,cursor,0);
        String wing = c.mode == Mode.JADE ? "wing_02" : "wing_04";
        if (!c.contains(a.distanceSquared()) || !wing.equals(s.wing()) || !s.receipts().contains(wing)
                || !s.player().equals(a.source()) || !s.player().equals(cursor.player())
                || s.revision()!=a.revision() || a.sequence()<=cursor.sequence()
                || !s.checks().containsAll(EnumSet.allOf(Check.class)) || s.quietSeconds()<30
                || now<cursor.nextSecond() || now>=proof.receiptExpiry || now>Long.MAX_VALUE-60
                || !proof.rankingExcluded || !proof.targetAndAreaVerified
                || !(proof.nearestOtherSquared>160*160) || a.playersInRange()!=1
                || !a.natural() || !a.exclusive() || !a.sameWorld() || !a.safeTarget()
                || !a.original() || !a.belowCap() || !(base>0 && base<1)) return unchanged;
        var next = new Cursor(s.player(),a.sequence(),now+(c.mode==Mode.JADE ? 60 : 30));
        // JOURNAL models a validated, distinct completed observation. 10 ordinary tenths plus 1 bonus.
        if (c.mode==Mode.JOURNAL) return new Outcome(base,next,11);
        if (c.mode==Mode.JADE) {
            double delta=jadeDelta(base,farther);
            return delta>0 ? new Outcome(base+delta,next,0) : unchanged;
        }
        return new Outcome(Math.min(1,base*1.10),next,0);
    }

    static void check(Config c) {
        var id = new UUID(0,1);
        var cursor = new Cursor(id,0,0);
        var checks = EnumSet.allOf(Check.class);
        String wing = c.mode==Mode.JADE ? "wing_02" : "wing_04";
        var s = new Session(id,7,wing,Set.of(wing),checks,30);
        double base = c.mode==Mode.JADE ? 0.4 : 1d/8192;
        var a = new Attempt(id,7,1,true,true,true,true,true,true,1,1024,base);
        var ok = new Proof(s,a,500,40000,true,true);
        var result = evaluate(c,ok,cursor,100,.5);
        var same = new Outcome(base,cursor,0);
        if (c.mode==Mode.OFF) { assert same.equals(result); return; }
        assert c.contains(256) && c.contains(c.radius*c.radius);
        assert !c.contains(255.999) && !c.contains(c.radius*c.radius+0.001);
        assert !c.contains(Double.NaN) && c.contains(1600)==(c.radius==64);
        assert Math.abs(result.probability-(c.mode==Mode.JOURNAL ? base : base*1.1))<1e-12;
        if (c.mode==Mode.JADE) {
            assert evaluate(c,ok,cursor,100,0).equals(same);
            assert evaluate(c,ok,cursor,100,.01).equals(same);
        }
        assert result.personalTenths==(c.mode==Mode.JOURNAL ? 11 : 0);
        if (c.mode==Mode.JOURNAL) {
            int tenths=0;
            var ledger=cursor;
            for (int i=1;i<=10;i++) {
                var observation = new Attempt(id,7,i,true,true,true,true,true,true,1,1024,base);
                var item = new Proof(s,observation,500,40000,true,true);
                var credit=evaluate(c,item,ledger,100+30*i,0);
                assert credit.probability==base;
                ledger=credit.cursor;
                tenths+=credit.personalTenths;
                assert evaluate(c,item,ledger,130+30*i,0).personalTenths==0;
            }
            assert tenths==110;
        }
        var later = new Attempt(id,7,2,true,true,true,true,true,true,1,1024,base);
        var next = new Proof(s,later,500,40000,true,true);
        assert evaluate(c,next,result.cursor,result.cursor.nextSecond()-1,.5).cursor.equals(result.cursor);
        assert evaluate(c,next,result.cursor,result.cursor.nextSecond(),.5).cursor.sequence()==2;
        var revoked = new Session(id,7,wing,Set.of(),checks,30);
        assert evaluate(c,new Proof(revoked,a,500,40000,true,true),cursor,100,.5).equals(same);
        var switched = new Session(id,8,wing,Set.of(wing),checks,30);
        assert evaluate(c,new Proof(switched,a,500,40000,true,true),cursor,100,.5).equals(same);
        assert evaluate(c,ok,result.cursor,200,.5).cursor.equals(result.cursor);
        assert evaluate(c,ok,cursor,500,.5).equals(same);
        assert evaluate(c,new Proof(s,a,500,9,true,true),cursor,100,.5).equals(same);
        assert evaluate(c,new Proof(s,a,500,25600,true,true),cursor,100,.5).equals(same);
        assert evaluate(c,new Proof(s,a,500,40000,false,true),cursor,100,.5).equals(same);
        assert evaluate(c,new Proof(s,a,500,40000,true,false),cursor,100,.5).equals(same);
        var foreign = new Attempt(new UUID(0,2),7,1,true,true,true,true,true,true,1,1024,base);
        assert evaluate(c,new Proof(s,foreign,500,40000,true,true),cursor,100,.5).equals(same);
        for (var missing : Check.values()) {
            var partial = checks.clone();
            partial.remove(missing);
            var blocked = new Session(id,7,wing,Set.of(wing),partial,30);
            assert evaluate(c,new Proof(blocked,a,500,40000,true,true),cursor,100,.5).equals(same);
        }
    }

    // Deterministic midpoint quadrature. X/Z reflection symmetry is valid after averaging
    // fractional player offsets. Use the actual foot position, not the zone center.
    static void integrate(int radius, int steps, Mode mode) {
        long count=0, mixed=0;
        double pSum=0, deltaSum=0;
        for (int i=0;i<steps;i++) for (int j=0;j<32;j++)
        for (int ix=0;ix<4;ix++) for (int iz=0;iz<4;iz++) {
            double r=16+48*(i+.5)/steps, angle=(j+.5)*Math.PI/4/32;
            double x=(ix+.5)/4, z=(iz+.5)/4;
            double left=Math.ceil(x+r*Math.cos(angle)-4)+.5-x;
            double top=Math.ceil(z+r*Math.sin(angle)-4)+.5-z;
            int near=0,farther=0;
            for (int u=0;u<8;u++) for (int v=0;v<8;v++) {
                double d2=(left+u)*(left+u)+(top+v)*(top+v);
                if (d2>=256 && d2<=radius*radius) near++;
                if (d2>radius*radius) farther++;
            }
            double p=near/64d;
            count++;
            pSum+=p;
            if (jadeDelta(p,farther/64d)>0) {
                mixed++;
                deltaSum+=jadeDelta(p,farther/64d);
            }
        }
        double q=(double)mixed/count, p=pSum/count;
        System.out.printf(Locale.ROOT,"16..%d steps=%d mixed=%.5f selected=%.5f%n",radius,steps,q,p);
        for (int interval : new int[]{1,10,60}) {
            // Periodic single successful selection every interval seconds, independent zones.
            int skipJade=59/interval, skipEclipse=29/interval;
            double jade=3600d/interval*deltaSum/count/(1+skipJade*q);
            double eclipse=3600d/interval*p/(1+skipEclipse*p);
            if (mode!=Mode.OFF) {
                double delta=switch(mode) {
                    case JADE -> jade;
                    case ECLIPSE -> eclipse*.1/8192;
                    case JOURNAL -> eclipse/10;
                    default -> throw new AssertionError();
                };
                System.out.printf(Locale.ROOT,"%4d/h %s delta/h=%.8f%n",3600/interval,mode,delta);
                continue;
            }
            System.out.printf(Locale.ROOT,
                    "%4d/h jadeExtra/h=%.4f eclipseRolls/h=%.3f shinyExtra/h=%.8f journalExtra/h=%.3f%n",
                    3600/interval,jade,eclipse,eclipse*.1/8192,eclipse/10);
        }
    }

    public static void main(String[] args) throws Exception {
        var props = new Properties();
        try(var in=Files.newInputStream(Path.of("band-study.properties"))) { props.load(in); }
        var defaults=new Config(Mode.valueOf(props.getProperty("mode")),Integer.parseInt(props.getProperty("radius")));
        check(new Config(Mode.OFF,10));
        if (args.length!=0 && args.length!=2) throw new IllegalArgumentException("MODE RADIUS");
        if (args.length==2) defaults=new Config(Mode.valueOf(args[0]),Integer.parseInt(args[1]));
        check(defaults);
        System.out.println("Configured offline scenario: "+defaults);
        for(int radius:new int[]{32,64}) {
            for(var mode:List.of(Mode.JADE,Mode.ECLIPSE,Mode.JOURNAL)) check(new Config(mode,radius));
            if (defaults.mode==Mode.OFF || defaults.radius==radius) {
                integrate(radius,96,defaults.mode);
                integrate(radius,192,defaults.mode);
            }
        }
        System.out.println("OFF, both bands, personal progress, overlap and vetoes OK");
    }
}
