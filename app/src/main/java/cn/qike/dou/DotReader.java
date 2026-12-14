package cn.qike.dou;

import java.nio.ByteBuffer;

/**
 * Four-slot HUD reader. One instance per capture thread. All coordinates in
 * the public arrays refer to the current frame, ordered outside to inside.
 * A count of -1 means there is no reliable four-slot pattern this frame.
 */
public final class DotReader {
    public final int[] count = {-1, -1};
    public final float[] x = new float[8];
    public final float[] y = new float[8];

    // Some characters have an extra gauge above the slots. Test each side
    // separately. Only probe a few nearby pixels if the first probes are weak.
    private static final int[] ROWS = {138, 159, 134, 142, 155, 163};
    private static final int[] SHIFTS = {0, -4, 4};
    // Some recorders crop the status area or shift the viewport around a cutout.
    // Try a wider neighborhood only when the centered pattern has disappeared.
    private static final int[] EXTRA_X = {0, -4, 4, -8, 8, -12, 12, -16, 16, -20, 20, -24, 24};
    private static final int[] EXTRA_Y = {138,159,126,147,130,151,142,163,122,167};
    private static final int STRONG = 4 * 94;
    // Last good center on each side. Only a hint, and always revalidate all four slots.
    private final int[] lastShift=new int[2],lastRow=new int[2];
    private final int[] misses=new int[2];
    public void reset(){
        lastRow[0]=lastRow[1]=0;
        misses[0]=misses[1]=0;
    }
    private int oldW,oldH;

    /**
     * Reads RGBA_8888 in place. Offsets are measured in a 1200-high playfield:
     * positive X moves toward the middle, positive Y moves down.
     */
    public void read(ByteBuffer rgba, int width, int height, int rowStride, int pixelStride,
                     int offsetX, int leftY, int rightY, int spacingPercent) {
        read(rgba, width, height, rowStride, pixelStride,
                offsetX, leftY, spacingPercent, offsetX, rightY, spacingPercent);
    }

    /**
     * Independent left and right calibration. Each side with defaults 0,0,100
     * keeps its tracking history and can reacquire a shifted row automatically.
     */
    public void read(ByteBuffer rgba, int width, int height, int rowStride, int pixelStride,
                     int leftX, int leftY, int leftSpacing,
                     int rightX, int rightY, int rightSpacing) {
        count[0] = count[1] = -1;
        if (width < height || height < 140 || rgba == null || pixelStride < 3 ||
                rowStride < (long) (width - 1) * pixelStride + 3 ||
                (long) (height - 1) * rowStride + (long) (width - 1) * pixelStride + 3
                        > rgba.remaining()) return;

        // The supplied 2608 x 1200 frames have a centered 16:9 playfield.
        float scale = Math.min(height, width * (9f / 16f)) / 1200f;
        float top = height * 0.5f - 600f * scale;
        boolean leftAuto = leftX == 0 && leftY == 0 && leftSpacing == 100;
        boolean rightAuto = rightX == 0 && rightY == 0 && rightSpacing == 100;
        if(width!=oldW || height!=oldH) {
            oldW=width;oldH=height;
            reset();
        }
        // Reacquire both rows together after the whole HUD has disappeared.
        if(leftAuto && rightAuto && misses[0]>=2 && misses[1]>=2)reset();
        for (int side = 0; side < 2; side++) {
            boolean auto = side == 0 ? leftAuto : rightAuto;
            if (!auto) lastRow[side] = lastShift[side] = misses[side] = 0;
            int spacingPercent = side == 0 ? leftSpacing : rightSpacing;
            if (spacingPercent <= 0) continue;
            float step = 33.6f * scale * (spacingPercent / 100f);
            int offsetX = side == 0 ? leftX : rightX;
            int dir = side == 0 ? 1 : -1;
            float first = width * 0.5f + (1f + dir * (offsetX - 956f)) * scale;
            float rowTop = top + (side == 0 ? leftY : rightY) * scale;
            boolean tracking=auto && lastRow[side]!=0 && misses[side]<5;
            float bestX = first, bestY = rowTop + ROWS[0] * scale;
            int best = 0, bestShift=0, bestRow=0;
            if(lastRow[side]!=0){
                float sx=first+lastShift[side]*scale,sy=rowTop+lastRow[side]*scale;
                int result=candidate(rgba,width,height,rowStride,pixelStride,sx,sy,dir*step,scale);
                if(result>=0 && (result>>3)>=((result&7)==0?360:326)){
                    bestX=sx;bestY=sy;
                    bestShift=lastShift[side];bestRow=lastRow[side];
                    best=(result>>3)+25;
                    count[side]=result&7;
                }
            }
            if(best<STRONG) {
                search:
                for (int dx : SHIFTS) {
                    float sx = first + dx * scale;
                    for (int row : ROWS) {
                        float sy = rowTop + row * scale;
                        int result = candidate(rgba, width, height, rowStride, pixelStride,
                                sx, sy, dir * step, scale);
                        if (result < 0) continue;
                        if(tracking && (result&7)==0 && (Math.abs(dx-lastShift[side])>8 ||
                                Math.abs(row-lastRow[side])>9))continue;
                        int score = (result >> 3) - Math.abs(dx) * 3;
                        if (score > best) {
                            best = score;
                            bestX = sx;
                            bestY = sy;
                            bestShift=dx;bestRow=row;
                            count[side] = result & 7;
                            if (best >= STRONG) break search;
                        }
                    }
                }
                if((best==0 || count[side]==0 && best<400) && auto) {
                    for (int dx : EXTRA_X) {
                        float sx = first + dx * scale;
                        for (int row : EXTRA_Y) {
                            float sy = rowTop + row * scale;
                            int result = candidate(rgba, width, height, rowStride, pixelStride,
                                    sx, sy, dir * step, scale);
                            // Avoid false empties at alternating gaps between diamonds.
                            boolean moved=lastRow[side]==0 || Math.abs(lastShift[side]-dx)>8;
                            if(tracking && (result&7)==0 && (moved||Math.abs(row-lastRow[side])>9))continue;
                            if(result<0 || (result>>3)<((result&7)==0?(moved?400:335):330))continue;
                            int score=(result>>3)-Math.abs(dx);
                            if(score>best){
                                best=score;
                                bestX=sx;bestY=sy;
                                bestShift=dx;bestRow=row;
                                count[side]=result&7;
                            }
                        }
                    }
                }
            }
            if(auto && best>0){
                lastRow[side]=bestRow;
                lastShift[side]=bestShift;
                misses[side]=0;
            }else if(auto && lastRow[side]!=0){
                // Don't let the guide jump up to the energy bar when an emoji crosses a slot.
                bestX=first+lastShift[side]*scale;
                bestY=rowTop+lastRow[side]*scale;
                if(++misses[side]>=8)lastRow[side]=0;
            }
            for (int i = 0; i < 4; i++) {
                x[side * 4 + i] = bestX + i * dir * step;
                y[side * 4 + i] = bestY;
            }
        }
    }

    // Result packs score and count. The seven probes per slot compare its
    // core to the two rims. This rejects a flat blue background or gauge.
    private static int candidate(ByteBuffer buf, int w, int h, int stride, int pixel,
                                 float start, float cy, float dx, float s) {
        int row = (int) cy, up = (int) (cy - 5f * s), down = (int) (cy + 5f * s);
        if (cy - 5f * s < 0 || down >= h) return -1;
        int points = 0, score = 0, litColor = 0, goldGlare = 0, weak=0, pale=0, blueRed=0;
        int base = buf.position() + row * stride;
        float rim = Math.max(8f * s, Math.min(15f * s, Math.abs(dx) * 0.45f));
        for (int i = 0; i < 4; i++) {
            float cx = start + i * dx;
            if (cx - rim < 0 || cx + rim >= w) return -1;
            int c = base + (int) cx * pixel;
            int a = base + (int) (cx - 3.5f * s) * pixel;
            int b = base + (int) (cx + 3.5f * s) * pixel;
            int u = c + (up - row) * stride;
            int d = c + (down - row) * stride;
            int r = core(buf, c, a, b, u, d);
            int g = core(buf, c + 1, a + 1, b + 1, u + 1, d + 1);
            int blue = core(buf, c + 2, a + 2, b + 2, u + 2, d + 2);
            int l = base + (int) (cx - rim) * pixel;
            int m = base + (int) (cx + rim) * pixel;
            int edgeG = ((buf.get(l + 1) & 255) + (buf.get(m + 1) & 255)) / 2;

            if (r < 80 && g >= 20 && g <= 92 && blue >= 54 && blue <= 145 &&
                    blue - r >= 22 && blue - g >= 5 && edgeG - g >= 8) {
                // An empty socket is a visible navy diamond with a teal rim.
                // Never count missing, black or occluded sockets as zero.
                if((blue-r<31||blue-g<14||edgeG-g<14)&&++weak>1)return -1;
                int error = Math.abs(r - 28) + Math.abs(g - 51) + Math.abs(blue - 93);
                score += 80 - Math.min(65, (error*3)/4) + Math.min(42, edgeG - g);
            } else {
                // A lit socket after an empty one usually indicates animation,
                // a transient obstruction or a misplaced sampling window.
                if (points != i) return -1;
                if (g >= 136 && blue >= 176 && blue + 14 >= g &&
                        blue + 9 >= r && g - edgeG >= 29) {
                    // The streaks between empty diamonds can be bright turquoise. A lit
                    // diamond also has a near-white core, including a strong red channel.
                    if (r<60 || g<164 || blue<186) pale++;
                    blueRed+=r;
                    if (litColor == 2) return -1;
                    litColor = 1;
                    score += 47 + Math.min(73, (g - edgeG) / 2);
                } else if (r >= 175 && g >= 92 && r - blue >= 30 && g + 15 >= blue) {
                    if (litColor == 1) return -1;
                    litColor = 2;
                    int edgeR = ((buf.get(l) & 255) + (buf.get(m) & 255)) / 2;
                    // At full charge two adjacent sockets can share a golden flare.
                    int contrast=Math.max(r-edgeR,g-edgeG);
                    if (contrast < 23) {
                        if(r<207||g<138||g-blue<44||++goldGlare>2)return -1;
                        score+=62;
                    }else score += 47 + Math.min(73,contrast/2);
                } else {
                    return -1;
                }
                points++;
            }
        }
        if(goldGlare>0 && points!=4 || pale>0 && pale*2>=points)return -1;
        if(litColor==1 && points==4 && (pale>0 || blueRed<440))return -1;
        return score < 4 * 76 ? -1 : (score << 3) | points;
    }

    private static int core(ByteBuffer buf, int c, int a, int b, int u, int d) {
        return (2 * (buf.get(c) & 255) + (buf.get(a) & 255) + (buf.get(b) & 255)
                + (buf.get(u) & 255) + (buf.get(d) & 255) + 3) / 6;
    }
}
