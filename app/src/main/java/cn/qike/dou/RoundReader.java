package cn.qike.dou;

import java.nio.ByteBuffer;

/** Detect the rising edge of the game's white "60" clock, independently of bean counts. */
public final class RoundReader {
    // 28 x 18 binary strokes. Compare the two digits separately so that a
    // perfect trailing zero cannot compensate for reading a five as a six.
    private static final int[] SIXTY = {
            0x0801f80, 0x3e07fc0, 0x7e01fe0, 0x7f007f0, 0x7f803f0, 0xefc01f8,
            0xc7e00f8, 0x83f07fc, 0x81f0ffc, 0x80f187c, 0x80fb03e, 0x807b01c,
            0x807b01c, 0x407b01c, 0x407b01c, 0x20f1818, 0x39f0e78, 0x1fc07f0
    };
    private static final int MAX_ERRORS = 38;
    private static final long MIN_ROUND_MS = 9000;
    private final long[] rows = new long[45];
    private final long[] highlights = new long[45];
    private final int[] columns = new int[36];
    private boolean latched;
    private int hits, misses;
    private long lastAt = -1, lastSixty = -1, firedAt = -1;

    public void clear() {
        latched = false;
        hits = misses = 0;
        lastAt = lastSixty = firedAt = -1;
    }

    /** Probe the existing clock region through an obstruction only while needed. */
    static boolean watch(long now,long lastHud,int interval,Cooldown left,Cooldown right){
        return (lastHud>=0 && now-lastHud<=Cooldown.HUD_GRACE_MS+interval)
                || left.remaining(now)>0 || right.remaining(now)>0;
    }

    /** Call on eligible frames about every 200 ms. Count a held 60 exactly once. */
    public boolean started(ByteBuffer rgba, int w, int h, int rowStride, int pixelStride, long nowMs) {
        if (lastAt == nowMs) return false;
        if (nowMs < lastAt || (lastAt >= 0 && nowMs - lastAt > MIN_ROUND_MS)) clear();
        if (lastAt >= 0 && nowMs - lastAt > 700) hits = 0;
        lastAt = nowMs;
        if (!isSixty(rgba, w, h, rowStride, pixelStride)) {
            hits = 0;
            // The opening animation can obscure a held 60 for about one second.
            if (++misses >= 3 && nowMs - lastSixty >= 2000) latched = false;
            return false;
        }
        misses = 0;
        lastSixty = nowMs;
        if (latched || ++hits < 2) return false;
        latched = true;
        // Suppress a second edge during a longer intro flash. Keep it latched
        // until the clock changes again so the same 60 cannot immediately refire.
        if (firedAt >= 0 && nowMs - firedAt < MIN_ROUND_MS) return false;
        firedAt = nowMs;
        return true;
    }

    private boolean isSixty(ByteBuffer b, int w, int h, int stride, int pixel) {
        if (b == null || w < h || h < 200 || pixel < 3 ||
                (long) (w - 1) * pixel + 3 > stride ||
                (long) (h - 1) * stride + (long) (w - 1) * pixel + 3 > b.remaining()) return false;
        // Normalized to the 592-high recording. Search cutout/viewport offsets
        // by shifting a small bit grid, not by rereading the frame per offset.
        float game = Math.min(h, w * (9f / 16f));
        float s = game / 592f;
        float top = (h - game) * .5f;
        for (int i = 0; i < columns.length; i++) {
            columns[i] = (int) (w * .5f + (3 * i - 54.5f) * s) * pixel;
        }
        for (int j = 0; j < rows.length; j++) {
            int base = b.position() + (int) (top + (38f + 1.5f * j) * s) * stride;
            long bits = 0L, bright=0L;
            for (int i = 0; i < columns.length; i++) {
                int p = base + columns[i];
                int low=Math.min(b.get(p)&255,Math.min(b.get(p+1)&255,b.get(p+2)&255));
                if(low>160)bits|=1L<<i;
                if(low>212)bright|=1L<<i;
            }
            rows[j] = bits;
            highlights[j]=bright;
        }
        return matches(rows)||matches(highlights);
    }
    private static boolean matches(long[] rows){
        for (int y = 0; y <= 10; y++) {
            for (int x = 0; x <= 8; x++) {
                int left = 0, right = 0;
                for (int j = 0; j < SIXTY.length; j++) {
                    int diff = (int) (rows[y + 2 * j] >>> x) ^ SIXTY[j];
                    left += Integer.bitCount(diff & 0x3fff);
                    right += Integer.bitCount((diff >>> 14) & 0x3fff);
                    if (left > MAX_ERRORS || right > MAX_ERRORS) break;
                }
                if (left <= MAX_ERRORS && right <= MAX_ERRORS) return true;
            }
        }
        return false;
    }
}
