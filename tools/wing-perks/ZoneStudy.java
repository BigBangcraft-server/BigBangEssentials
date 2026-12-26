import java.util.Locale;
import java.util.SplittableRandom;

/**
 * Offline sensitivity study, never shipped. One guaranteed selection per second over
 * equal-weight, flat, valid ground. No crowd, biome, altitude, chunk or entity veto.
 * Treat the same shape as the unboosted control. Changing shape on equip is invalid.
 */
class ZoneStudy {
    static final int N = 5_000_000;
    static final class Scenario {
        final int length;
        int mixed, local, jade, eclipse, jadeNext, eclipseNext;
        double expectedLocal, extraLocal, passWithLocal;
        Scenario(int length) { this.length = length; }

        // All examined centers and all entity feet must stay at least eight blocks away.
        static int count(double x,double z,int n,int m) {
            double dx=Math.max(0,Math.abs(x)-(n-1)*.5);
            double dz=Math.max(0,Math.abs(z)-(m-1)*.5);
            if (dx*dx+dz*dz>100) return 0;
            int near=0;
            for (int i=0;i<n;i++) for (int j=0;j<m;j++) {
                double xx=x+i-(n-1)*.5, zz=z+j-(m-1)*.5;
                double d=xx*xx+zz*zz;
                if (d<64 || (xx-.5)*(xx-.5)+(zz-.5)*(zz-.5)+1<64) return -1;
                if (d<=100) near++;
            }
            return near;
        }

        void sample(int t,double x,double z,double u) {
            if (Math.abs(z)>Math.abs(x)) { double temp=x; x=z; z=temp; }
            int near=count(x,z,length,64/length);
            if (near<0) near=count(x,z,8,8);
            if (near<0) throw new AssertionError();
            double p=near/64d;
            expectedLocal+=p;
            // Sensitivity only: eight independent draws with replacement on the same support.
            if (p>0) passWithLocal+=1-Math.pow(1-p,8);
            if (p>0 && p<1) {
                mixed++;
                if (t>=jadeNext) {
                    jadeNext=t+60;
                    jade++;
                    extraLocal+=Math.min(1,1.1*p)-p;
                }
            }
            if (u<p) {
                local++;
                if (t>=eclipseNext) {
                    eclipseNext=t+30;
                    eclipse++;
                }
            }
        }

        static double eclipsePerHour(double p) {
            // After one hit, skip the next 29 seconds. Mean cycle is 29 + 1/p.
            return 3600*p/(1+29*p)*.1/8192;
        }
        void report() {
            double perHour=3600d/N;
            System.out.printf(Locale.ROOT,
                    "%dx%d mixed=%d/%d localDraws=%d jadeEligible=%d eclipseEligible=%d "
                    +"expectedLocal/h=%.8f jadeAddedLocal/h=%.8f sampledShinyDelta/h=%.10f expectedShinyDelta/h=%.10f eightDrawShinyDelta/h=%.10f%n",
                    length,64/length,mixed,N,local,jade,eclipse,expectedLocal*perHour,
                    extraLocal*perHour,eclipse*.1/8192*perHour,eclipsePerHour(expectedLocal/N),eclipsePerHour(passWithLocal/N));
        }
    }
    public static void main(String[] args) {
        var rng = new SplittableRandom(1636);
        var cases = new Scenario[]{new Scenario(8),new Scenario(16),new Scenario(32)};
        for (int t=0;t<N;t++) {
            double px=rng.nextDouble(), pz=rng.nextDouble();
            double r=16+48*rng.nextFloat(), a=2*Math.PI*rng.nextDouble();
            double x=Math.ceil(px+r*Math.cos(a)-4)+4-px;
            double z=Math.ceil(pz+r*Math.sin(a)-4)+4-pz;
            double u=rng.nextDouble();
            for (var scenario:cases) scenario.sample(t,x,z,u);
        }
        for (var scenario:cases) scenario.report();
    }
}
