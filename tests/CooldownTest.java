package cn.qike.dou;

/** Desktop regression suite. No Android or test framework dependency. */
public final class CooldownTest {
    private static int assertions;

    private static void check(boolean pass, String detail) {
        ++assertions;
        if (!pass) throw new AssertionError(detail);
    }

    private static long feed(Cooldown cd, long at, int step, int... values) {
        for (int value : values) {
            cd.update(value, at, true, true);
            at += step;
        }
        return at;
    }

    private static void transitions(int step, boolean ignoreUltimate, boolean onlyOne) {
        for (int from = 0; from <= 4; from++) {
            for (int to = 0; to <= 4; to++) {
                Cooldown cd = new Cooldown();
                cd.update(from, 0, ignoreUltimate, onlyOne);
                check(cd.count() == -1, "initial sample");
                cd.update(from, step, ignoreUltimate, onlyOne);
                check(cd.count() == from, "initial pair");
                int t = step * 2;
                cd.update(to, t, ignoreUltimate, onlyOne);
                check(cd.count() == from && cd.remaining(t) == 0, "one frame");
                for (int dt = step; dt <= 600; dt += step) {
                    cd.update(to, t + dt, ignoreUltimate, onlyOne);
                }
                check(cd.count() == to, "stable result");
                boolean timer = from - to == 1
                        || (from - to == 4 && !ignoreUltimate)
                        || (!onlyOne && (from - to == 2 || from - to == 3));
                check(cd.remaining(t + 600) == (timer ? 14400 : 0),
                        "transition " + from + "->" + to + ", " + cd.event());
                check(cd.remaining(t + 15000) == 0, "deadline");
            }
        }
    }

    private static void configuredTransitions(int step, int duration, int frames) {
        Cooldown cd = new Cooldown();
        cd.configure(duration, frames);
        for (int from : new int[]{1, 4}) {
            cd.reset();
            for (int f = 1; f <= frames; f++) {
                cd.update(from, (f - 1) * step, true, true);
                check(cd.count() == (f == frames ? from : -1), "configured baseline");
            }
            int lossAt = frames * step;
            for (int f = 1; f <= frames; f++) {
                int age = (f - 1) * step;
                cd.update(0, lossAt + age, true, true);
                check(cd.count() == (f == frames ? 0 : from), "configured drop");
                check(cd.remaining(lossAt + age) ==
                        (f == frames && from == 1 ? duration - age : 0), "configured timer");
            }
            check(cd.remaining(lossAt + duration) == 0, "configured deadline");
        }
    }

    public static void main(String[] args) {
        for (int step : new int[]{50, 80, 100, 150, 200, 250}) {
            for (int frames = 1; frames <= 4; frames++) {
                for (int duration : new int[]{10000, 13750, 15000, 20000}) {
                    configuredTransitions(step, duration, frames);
                }
            }
            for (int mode = 0; mode < 4; mode++) {
                transitions(step, (mode & 1) != 0, (mode & 2) != 0);
            }
            Cooldown cd = new Cooldown();
            long next = feed(cd, 0, step, 1, 1, 0, -1, 0);
            check(cd.remaining(next) == 15000 - 3 * step, "last bean with gap");
            check(cd.count() == 0, "stable zero");
            cd.reset();
            next = feed(cd, 0, step, 4, 4, 3, 3, 2, 2, 1, 1, 0, 0);
            check(cd.count() == 0 && cd.remaining(next) == 0, "gradual ultimate");
            cd.reset();
            next = feed(cd, 0, step, 4, 4, 3, 2, 1, 0, 0);
            check(cd.remaining(next) == 0, "rapid ultimate");
            cd.reset();
            feed(cd,0,80,4,4,0,0,3,3,3,3,3);
            check(cd.remaining(800)==14360,"blue flash masking 4 to 3");
            cd.reset();
            feed(cd,0,80,4,4,0,0,0,0,0,3,3,3,3,3);
            check(cd.remaining(960)==0,"do not undo real ultimates");
            cd.reset();
            next = feed(cd, 0, step, 4, 4, 3, 3, 4, 4);
            check(cd.remaining(next) == 15000 - 4 * step, "full, spend, regain");
        }

        Cooldown cd = new Cooldown();
        feed(cd, 0, 100, 1, 1);
        String baseline = cd.event();
        feed(cd, 200, 100, 1, -1, 1, 0, 1, 1, 3, 1, 1);
        check(cd.event() == baseline && cd.remaining(1100) == 0, "flicker");
        feed(cd, 1100, 100, 0, 0);
        check(cd.event() != baseline && cd.remaining(1200) == 14900, "last bean");
        String fired = cd.event();
        feed(cd, 1300, 100, 0, -1, 0);
        check(cd.event() == fired, "no per-frame events");
        feed(cd, 1600, 100, 2, 2, 1, 1, 0, 0);
        check(cd.remaining(2200) == 13900, "no reset during cooldown");
        feed(cd, 2200, 100, 1, 1, -1, -1, -1, -1, -1);
        check(cd.count() == 1, "brief loss");
        cd.update(-1, 4100, true, true);
        check(cd.count() == 1 && cd.remaining(4100) == 12000, "retain count during grace");
        cd.update(-1,5399,true,true);
        check(cd.count()==1&&cd.remaining(5399)==10701,"before grace expires");
        cd.update(-1,5400,true,true);
        check(cd.count()==-1&&cd.remaining(5400)==10700,"count expires, timer continues");
        cd.reset();
        feed(cd, 4200, 100, 0, 0);
        check(cd.remaining(4300) == 0, "reacquisition");
        feed(cd, 4400, 100, 1, 1, 0);
        feed(cd, 5400, 100, 0);
        check(cd.count() == 1, "stale candidate");
        cd.update(0, 5500, true, true);
        check(cd.remaining(5500) == 14900, "retry after stale candidate");
        cd.reset();
        check(cd.remaining(5500) == 0 && cd.count() == -1, "manual reset");
        feed(cd, 0, 100, 2, 2, 1, 1);
        for (long t = 400; t <= 15000; t += 100) cd.update(1, t, true, true);
        feed(cd, 15100, 100, 0, 0);
        check(cd.remaining(15200) == 14900, "instant second use at old deadline");
        cd.reset();
        feed(cd,0,100,2,2,1,1);
        for(long t=400;t<=15000;t+=100)cd.update(1,t,true,true);
        feed(cd, 15300, 100, 1, 1, 0, 0);
        check(cd.remaining(15600) == 14900, "next cooldown");
        cd.reset();
        cd.configure(9980, 0);
        feed(cd, 0, 100, 1, 0);
        check(cd.remaining(100) == 10000, "clamp low");
        cd.configure(22000, 6);
        check(cd.remaining(200) == 9900, "keep active deadline");
        cd.reset();
        feed(cd, 0, 250, 1, 1, 1, 1, 0, -1, 0, -1, 0, -1, 0);
        check(cd.remaining(2500) == 18500, "clamp high, pairwise gaps");
        cd.configure(10000, 1);
        check(cd.remaining(2600) == 18400, "keep active duration after decrease");
        feed(cd, 4500, 100, 1, 0);
        check(cd.remaining(4600) == 16400, "an input gap cannot replace a confirmed deadline");
        cd.reset();
        feed(cd, 4700, 100, 1, 0);
        check(cd.remaining(4800) == 10000, "retain settings after reset");
        // Recreate the phone log. Samples are spaced 80 ms apart. The old
        // 3->2 spend was confirmed at 33.2s, with the next confirmed at 48.1s.
        cd=new Cooldown();
        for(long t=32960;t<48000;t+=80){
            int raw=t<33120?3:t<34320?2:3;
            cd.update(raw,t,true,true);
        }
        cd.update(2,48000,true,true);
        cd.update(2,48080,true,true);
        check(cd.remaining(48080)==14920 && cd.event().contains("秒替"),"Android 16 log");
        for(long t=48160;t<51200;t+=80)cd.update(-1,t,true,true,true);
        check(cd.count()==2&&cd.remaining(51120)==11880,"last sample inside grace");
        cd.update(-1,51160,true,true,true);
        check(cd.count()==-1&&cd.remaining(51200)==11800,"lone occlusion keeps deadline");
        cd.update(1,51200,true,true,true);cd.update(1,51280,true,true,true);
        check(cd.count()==1 && cd.remaining(51280)==11720,"no invented spend on recovery");
        cd.update(-1,53100,true,true,false);
        check(cd.remaining(53100)==9900&&cd.count()==1,"first blank keeps the clock");
        cd.update(-1,56100,true,true,false);
        check(cd.remaining(56100)==6900&&cd.count()==-1,"both hidden keep deadline");
        for(int margin:new int[]{0,80,160,280,350,351,400,600,900}){
            cd.reset();
            feed(cd,0,80,2,2,1,1);
            long nextLoss=15160-margin;
            for(long t=320;t<nextLoss;t+=80)cd.update(1,t,true,true);
            cd.update(0,nextLoss,true,true);cd.update(0,nextLoss+80,true,true);
            check((cd.remaining(nextLoss+80)==14920)==(margin<=350),"margin "+margin);
        }
        System.out.println("CooldownTest OK (" + assertions + " checks)");
    }
}
