package cn.qike.dou;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Low-rate, single-threaded matcher for the white nickname inside parentheses.
 * All frame data stays in the caller's buffer. The saved value is a compact
 * 1-bit glyph mask, not the player's name in plain text or a screenshot.
 */
public final class NameReader {
    private static final int COLS = 400, ROWS = 30, MASK = 0xffff;
    // The two punctuation marks are the only reference glyphs shipped with the app.
    private static final int[] BRACKETS = {0,0x0f80,0x7ff8,0x6038,0,0x7cf8,0x3ff0,0};
    private final int[] strip = new int[COLS];
    private final int[] rowOffset = new int[ROWS], rowFraction = new int[ROWS];
    private final int[] target;
    private final int ink;
    private final int[] offsetX, offsetY;
    private float edgeX, edgeY, step;
    /** Similarity in percent, not probability. Index 0 is left, 1 is right. */
    public final int[] scores = new int[2];
    /** Top left of the best candidate in source pixels. -1 means no candidate.
     * Scores for weak candidates are for diagnostics only; always use identify's return value. */
    public final int[] matchX = {-1, -1}, matchY = {-1, -1};

    public NameReader(String savedTemplate) {
        this(savedTemplate, 0, 0, 0, 0);
    }

    /** Each side has an independent translation in a 1200-high playfield. Positive = right/down. */
    public NameReader(String savedTemplate, int leftX, int leftY, int rightX, int rightY) {
        offsetX = new int[] {leftX, rightX};
        offsetY = new int[] {leftY, rightY};
        int[] candidate = decode(savedTemplate);
        target = candidate != null ? candidate : new int[0];
        int total = 0;
        for (int column : target) total += Integer.bitCount(column);
        ink = total;
    }

    /** Number of columns in the current 16-row mask. Each cell is gameHeight / 480 pixels. */
    public int templateWidth() { return target.length; }

    private static int[] decode(String s) {
        if (s == null || s.length() < 4 * 32 || s.length() > 4 * 166 || s.length() % 4 != 0) return null;
        int[] a = new int[s.length() / 4];
        int total = 0;
        for (int i = 0; i < a.length; i++) {
            for (int j = 0; j < 4; j++) {
                int v = Character.digit(s.charAt(i * 4 + j), 16);
                if (v < 0) return null;
                a[i] = (a[i] << 4) | v;
            }
            total += Integer.bitCount(a[i]);
        }
        return total > a.length && total < 11 * a.length ? a : null;
    }

    private static boolean valid(ByteBuffer b, int w, int h, int row, int px) {
        return b != null && h >= 300 && w > h && px >= 3 && row >= (long) w * px &&
                (long) (h - 1) * row + (long) (w - 1) * px + 3 <= b.remaining();
    }

    private static int white(ByteBuffer b, int i, int shift) {
        // One absolute read, discarding alpha whichever way the buffer is viewed.
        int c = b.getInt(i) >>> shift;
        return Math.min(c & 255, Math.min((c >>> 8) & 255, (c >>> 16) & 255));
    }

    // Only two narrow bands are sampled, normalized to a 480-pixel-high viewport.
    // Each 30-bit column can be shifted to search several name baselines cheaply.
    private void sample(ByteBuffer b, int w, int h, int row, int px, int side) {
        float gameHeight = Math.min(h, w * (9f / 16f));
        step = gameHeight / 480f;
        edgeX = w * .5f + (side == 0 ? -432f : 32f) * step + offsetX[side] * (gameHeight / 1200f);
        edgeY = (h - gameHeight) * .5f + step * 11f + offsetY[side] * (gameHeight / 1200f);
        float startX = edgeX + step * .5f - .5f;
        float startY = edgeY + step * .5f - .5f;
        int shift = b.order() == ByteOrder.LITTLE_ENDIAN ? 0 : 8;
        int base = b.position(), last = b.limit() - 4 - row - px;
        // All 400 columns share the same vertical sample positions.
        for(int j=0;j<ROWS;j++){
            float y=startY+step*j;
            int cy=(int)y;
            rowOffset[j]=y<0||y>=h-1?-1:base+row*cy;
            rowFraction[j]=(int)((y-cy)*256);
        }
        for (int i = 0; i < COLS; i++) {
            float x = startX + step * i;
            int cx = (int) x;
            int bits = 0;
            if (x >= 0 && x < w - 1 && (side == 0 ? x < w * .5f : x >= w * .5f)) {
                int dx = (int) ((x - cx) * 256);
                for (int j = 0; j < ROWS; j++) {
                    if(rowOffset[j]<0)continue;
                    int dy=rowFraction[j];
                    int offset = rowOffset[j] + px * cx;
                    if (offset > last) continue;
                    int a = white(b, offset, shift) * (256 - dx);
                    if(dx!=0)a+=white(b, offset + px, shift) * dx;
                    int level = a * (256 - dy);
                    if (dy != 0) {
                        int c = white(b, offset + row, shift) * (256 - dx);
                        if(dx!=0)c+=white(b, offset + row + px, shift) * dx;
                        level += c * dy;
                    }
                    if (level >= (138 << 16)) bits |= 1 << j;
                }
            }
            strip[i] = bits;
        }
    }

    /** Returns the player's side (0 left, 1 right), or -1 for no/ambiguous evidence. */
    public int identify(ByteBuffer rgba, int width, int height, int rowStride, int pixelStride) {
        scores[0] = scores[1] = 0;
        matchX[0] = matchX[1] = matchY[0] = matchY[1] = -1;
        if (target.length==0 || !valid(rgba, width, height, rowStride, pixelStride)) return -1;
        for (int side = 0; side < 2; side++) {
            sample(rgba, width, height, rowStride, pixelStride, side);
            scores[side] = match(side);
        }
        int best = scores[0] > scores[1] ? 0 : 1;
        // Even the same inscription can differ in score after subpixel resampling.
        // Refuse two strong matches instead of picking whichever scaled more cleanly.
        int other = scores[1 - best];
        return scores[best] >= 50 && other < 60 && scores[best] - other >= 11 ? best : -1;
    }

    // Binary normalized cross-correlation. A white flash or a dark region is not a name.
    private int match(int side) {
        int n = target.length, area = n * 16;
        int bx = -1, by = -1;
        double best = 0;
        for (int y = 0; y <= ROWS - 16; y++) {
            int pixels = 0;
            for (int i = 0; i < n - 1; i++) pixels += Integer.bitCount((strip[i] >>> y) & MASK);
            for (int x = 0; x <= COLS - n; x++) {
                pixels += Integer.bitCount((strip[x + n - 1] >>> y) & MASK);
                if (pixels * 2 >= ink && pixels * 2 <= ink * 3 && pixels < area) {
                    int overlap = 0;
                    for (int j = 0; j < n; j++) {
                        overlap += Integer.bitCount((strip[x + j] >>> y) & target[j]);
                    }
                    int cov = area * overlap - ink * pixels;
                    if (cov > 0) {
                        double score = (double) cov * cov / (pixels * (area - pixels));
                        if (score > best) { best = score; bx = x; by = y; }
                    }
                }
                pixels -= Integer.bitCount((strip[x] >>> y) & MASK);
            }
        }
        if (bx >= 0) {
            matchX[side] = Math.max(0, Math.round(edgeX + bx * step));
            matchY[side] = Math.max(0, Math.round(edgeY + by * step));
        }
        return (int) Math.round(100 * Math.sqrt(best / (ink * (area - ink))));
    }

    /**
     * Learn after the HUD is visible. Length is the number of full-width cells,
     * 2..10. Return an empty string if no convincing pair of parentheses is found.
     * On success, persist the result and pass it to a new NameReader.
     */
    public String learn(ByteBuffer rgba, int width, int height, int rowStride, int pixelStride,
                        int mySide, int charCount) {
        if (mySide < 0 || mySide > 1 || charCount < 2 || charCount > 10 ||
                !valid(rgba, width, height, rowStride, pixelStride)) return "";
        sample(rgba, width, height, rowStride, pixelStride, mySide);
        int best = Integer.MAX_VALUE, bx = 0, by = 0, bn = 0;
        int alternative = Integer.MAX_VALUE;
        for (int y = 0; y <= ROWS - 16; y++) {
            for (int x = 0; x <= COLS - 33; x++) {
                int open = difference(x, y, 0);
                if (open > 19) continue;
                // The nickname ends the nameplate. Prefer a following gap and
                // check competing lengths before saving an unrelated text fragment.
                for (int n = 33; n <= 163 && x + n <= COLS; n++) {
                    int chars = (n - 1) / 15;
                    int error = Math.abs(n - (chars * 15 + 8));
                    if (error > 5) continue;
                    int close = difference(x + n - 4, y, BRACKETS.length - 4);
                    if (close > 19) continue;
                    int trailing = 0;
                    for (int i = x + n; i < x + n + 7 && i < COLS; i++)
                        trailing += Integer.bitCount((strip[i] >>> y) & 0x3ffc);
                    int cost = (open + close + trailing) * 2 + error * 3 + Math.abs(y - 7);
                    if (mySide == 1) cost += Math.abs(x + n - 349) / 3;
                    if (chars != charCount) {
                        alternative = Math.min(alternative, cost);
                    } else if (cost < best) {
                        best = cost;
                        bx = x;
                        by = y;
                        bn = n;
                    }
                }
            }
        }
        if (best > 58 || best - 3 > alternative) return "";
        return encode(bx, by, bn, 4);
    }

    /**
     * Pick an arbitrary 2–10 character run in a screenshot, with or without brackets.
     * Coordinates are source pixels. Keep the same sampling pitch as the live search:
     * changing the height of the selection must not stretch the letters. Returns ""
     * if the selection cannot be matched reliably within the selected side's band.
     */
    public String learnBox(ByteBuffer b, int w, int h, int row, int px, int mySide,
                           float x, float y, float boxWidth, float boxHeight) {
        if (mySide < 0 || mySide > 1 || !valid(b, w, h, row, px)) return "";
        if (!(x >= 0 && y >= 0 && boxWidth > 0 && boxHeight > 0 &&
                x + boxWidth <= w && y + boxHeight <= h)) return "";
        if (mySide == 0 ? x + boxWidth > w * .5f : x < w * .5f) return "";
        sample(b, w, h, row, px, mySide);
        float columns = boxWidth / step, rows = boxHeight / step;
        if (columns < 25 || columns > 166.5f || rows < 10 || rows > 32) return "";
        int n = Math.min(166, Math.max(32, Math.round(columns)));
        int bx = Math.round((x + boxWidth * .5f - edgeX) / step - n * .5f);
        int center = Math.round((y + boxHeight * .5f - edgeY) / step);
        if (bx < 0 || bx > COLS - n || center < 5 || center > ROWS - 5) return "";

        // Center the 16-row window around actual strokes, tolerating imprecise drag endpoints.
        int[] density = new int[ROWS];
        for (int j = 0; j < ROWS; j++) {
            for (int i = bx; i < bx + n; i++) density[j] += (strip[i] >>> j) & 1;
        }
        int best = Integer.MIN_VALUE, by = -1;
        for (int j = Math.max(0, center - 12); j <= Math.min(ROWS - 16, center - 4); j++) {
            int score = -Math.abs(j + 8 - center) * Math.max(1, n / 8);
            for (int k = 0; k < 16; k++) score += density[j + k] * (k == 0 || k == 15 ? -2 : 1);
            if (score > best) { best = score; by = j; }
        }
        if (by < 0 || edgeY + by * step < 0 || edgeY + (by + 16) * step > h) return "";
        int lines = 0, transitions = 0, active = 0, gap = 0;
        for (int j = by; j < by + 16; j++) if (density[j] > 1) lines++;
        for (int i = bx; i < bx + n; i++) {
            int bits = (strip[i] >>> by) & MASK;
            if (bits != 0) { active++; gap = 0; }
            else if (++gap > 14) return "";
            if (i > bx) transitions += Integer.bitCount(bits ^ ((strip[i - 1] >>> by) & MASK));
        }
        if (lines < 8 || active * 2 < n || transitions < n * 2) return "";
        String result = encode(bx, by, n, 0);
        if (result.isEmpty()) return "";
        // No ambiguous templates: a pattern duplicated on the other side cannot identify us.
        NameReader check = new NameReader(result, offsetX[0], offsetY[0], offsetX[1], offsetY[1]);
        if (check.identify(b, w, h, row, px) != mySide || check.scores[mySide] < 90) return "";
        return result;
    }

    private String encode(int bx, int by, int bn, int margin) {
        StringBuilder result = new StringBuilder(bn * 4);
        int inside = 0;
        for (int i = 0; i < bn; i++) {
            int bits = (strip[bx + i] >>> by) & MASK;
            if (i >= margin && i < bn - margin) inside += Integer.bitCount(bits);
            for (int shift = 12; shift >= 0; shift -= 4) {
                result.append(Character.forDigit((bits >>> shift) & 15, 16));
            }
        }
        if (inside < (bn - margin * 2) * 2 || inside > (bn - margin * 2) * 10) return "";
        return result.toString();
    }

    private int difference(int x, int y, int from) {
        int distance = 0;
        for (int j = 0; j < 4; j++) {
            distance += Integer.bitCount(((strip[x + j] >>> y) & MASK) ^ BRACKETS[from + j]);
        }
        return distance;
    }
}
