package cn.qike.dou;

/**
 * 一侧一个实例。只在采样线程调用，统一使用单调递增的毫秒时间。
 * 每次获得一帧调用一次。无法读取时传入 -1，不能以 0 代替。
 */
public final class Cooldown {
    private static final long LOST_AFTER = 1_800L;
    static final long HUD_GRACE_MS = 3_000L;
    private static final long CONFIRM_WITHIN = 650L;
    private static final long FULL_DRAIN_GUARD = 300L;
    // A new, confirmed one-bean spend can precede our deadline by a few samples.
    // This doesn't shorten the displayed cooldown or release it without evidence.
    private static final long REPEAT_MARGIN = 350L;

    private int durationMs = 15_000;
    private int confirmations = 2;
    private int activeDuration;
    private int stable = -1;
    private int candidate = -1;
    private int candidateFrames;
    private long candidateAt;
    private long stableSince;
    private long lastValidAt = -1;
    private long missingAt = -1;
    private long lastUpdate = -1;
    private long fullDropAt = -1;
    private long clearedAt = -1;
    private long until;
    private boolean running;
    private String event = "等待奥义点";

    /** 设置保留至下次修改。已开始的计时按触发时的时长结束。 */
    public void configure(int durationMs, int confirmations) {
        this.durationMs = Math.max(10_000, Math.min(20_000, durationMs));
        this.confirmations = Math.max(1, Math.min(4, confirmations));
    }

    public int count() { return stable; }

    /** 只在状态变化时替换字符串，便于调用方按引用去重。 */
    public String event() { return event; }

    public long remaining(long nowMs) {
        return running ? Math.max(0L, Math.min(activeDuration, until - nowMs)) : 0L;
    }

    public void reset() {
        stable = candidate = -1;
        lastValidAt = lastUpdate = fullDropAt = clearedAt = missingAt = -1;
        running = false;
        until = 0;
        event = "等待奥义点";
    }

    public void update(int raw, long nowMs, boolean ignoreUltimate, boolean onlyOne) {
        update(raw,nowMs,ignoreUltimate,onlyOne,false);
    }

    public void update(int raw, long nowMs, boolean ignoreUltimate, boolean onlyOne, boolean otherVisible) {
        if (nowMs < lastUpdate) reset();
        if (nowMs == lastUpdate) return;
        boolean valid=raw>=0&&raw<=4;
        if(!valid && missingAt<0)missingAt=nowMs;
        // A gap invalidates the count, never a confirmed deadline. Reacquire
        // a fresh baseline before inferring any more spends.
        if (lastValidAt>=0 && (valid ? nowMs-lastValidAt>=LOST_AFTER
                                     : nowMs-missingAt>=HUD_GRACE_MS)) {
            stable=candidate=-1;
            lastValidAt=fullDropAt=clearedAt=-1;
            candidateFrames=0;
            event=running&&nowMs<until?"奥义点被遮挡，继续计时":
                    otherVisible?"单侧遮挡，等待识别奥义点":"等待重新识别奥义点";
        }
        if(valid)missingAt=-1;
        lastUpdate = nowMs;
        if (running && nowMs >= until) {
            running = false;
            event = "计时结束";
        }
        if (raw < 0 || raw > 4) return;
        long validGap = nowMs - lastValidAt;
        lastValidAt = nowMs;

        if (raw == stable) {
            candidate = -1;
            finishIfSettled(nowMs, ignoreUltimate, onlyOne);
            return;
        }
        // 仅限制相邻有效样本的间隔，首帧时间用于回溯计时。
        if (candidate != raw || validGap > CONFIRM_WITHIN) {
            candidate = raw;
            candidateAt = nowMs;
            candidateFrames = 0;
        }
        if (++candidateFrames < confirmations) return;
        candidate = -1;
        int before = stable;
        stable = raw;
        stableSince = candidateAt;
        // A blue flash can briefly darken all four slots. If three immediately
        // reappear, settle the whole transition as 4 -> 3, not 4 -> 0 -> 3.
        long flash=clearedAt;
        clearedAt=-1;
        if(before==0 && stable==3 && flash>=0 && stableSince-flash<=FULL_DRAIN_GUARD){
            fullDropAt=flash;
            finishIfSettled(nowMs,ignoreUltimate,onlyOne);
            return;
        }
        if (before < 0) {
            event = "已定位 " + stable + " 点";
            return;
        }
        if (stable > before) {
            if (fullDropAt >= 0) {
                // 已确认回涨，上一段消耗结束。
                consume(4, before, fullDropAt, ignoreUltimate, onlyOne);
            } else {
                event = before + "→" + stable + " 恢复奥义点";
            }
            return;
        }

        if (before == 4) fullDropAt = stableSince;
        if (fullDropAt >= 0) {
            // 满豆释放可能逐帧显示为 4→3→2→1→0，按整段下降处理。
            finishIfSettled(nowMs, ignoreUltimate, onlyOne);
        } else {
            consume(before, stable, stableSince, ignoreUltimate, onlyOne);
        }
    }

    private void finishIfSettled(long nowMs, boolean ignoreUltimate, boolean onlyOne) {
        if (fullDropAt >= 0 && (stable == 0 || nowMs - stableSince >= FULL_DRAIN_GUARD)) {
            consume(4, stable, fullDropAt, ignoreUltimate, onlyOne);
        }
    }

    private void consume(int before, int after, long firstSeen,
                         boolean ignoreUltimate, boolean onlyOne) {
        fullDropAt = -1;
        String change = before + "→" + after;
        if (before == 4 && after == 0 ? ignoreUltimate : onlyOne && before - after > 1) {
            if(before==4 && after==0)clearedAt=firstSeen;
            event = change + " 已过滤";
        } else if (firstSeen < until && (before-after!=1 || until-firstSeen>REPEAT_MARGIN)) {
            event = change + " 冷却中";
        } else {
            boolean again=firstSeen<until;
            activeDuration = durationMs;
            until = firstSeen + activeDuration;
            running = true;
            event = change + (again?" 开始计时（秒替）":" 开始计时");
        }
    }
}
