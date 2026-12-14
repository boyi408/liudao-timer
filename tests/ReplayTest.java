package cn.qike.dou;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;

/**
 * Desktop-only integration test. The two JPEGs are independent rounds.
 * Produce synthetic transitions in memory, without recording or exporting images.
 * java cn.qike.dou.ReplayTest first.jpg second.jpg
 */
public final class ReplayTest {
    private static final int LEFT = 0, RIGHT = 1;
    private enum View { ORIGINAL, EMPTY, COVERED, BLANK }
    private final BufferedImage first, second;
    private final DotReader dots = new DotReader();
    private final NameReader name;
    private final Cooldown[] timers = {new Cooldown(), new Cooldown()};
    private final int w, h, stride;
    private final ByteBuffer pixels;
    private final BufferedImage hud = new BufferedImage(2608, 240, BufferedImage.TYPE_INT_RGB);
    private final BufferedImage scaled;
    private long time;
    private long roundStart;
    private int mine;
    private int frames;
    private String scene;

    private ReplayTest(BufferedImage a, BufferedImage b, int height) {
        name = new NameReader(TestName.from(a));
        first = a;
        second = b;
        h = height;
        w = Math.round(h * 2608f / 1200);
        stride = (w * 4 + 64) & ~63;
        pixels = ByteBuffer.allocateDirect(stride * h);
        scaled = new BufferedImage(w, h / 5, BufferedImage.TYPE_INT_RGB);
    }

    private void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(w + "x" + h + " " + scene + " " + time + "ms: " + detail);
    }

    // Only the top fifth can contain the nickname or the four slots.
    private void paint(BufferedImage original, View view, boolean mirror, boolean swapNames) {
        scene = (original == first ? "4/0" : "0/1") + " " + view
                + (mirror ? " mirrored" : "") + (swapNames ? " names-swapped" : "");
        Graphics2D g = hud.createGraphics();
        g.drawImage(original, 0, 0, null);
        if (view == View.EMPTY) {
            if (original == first) {
                // The second JPEG has four visible empty sockets on the left.
                g.drawImage(second, 320, 115, 485, 180, 320, 115, 485, 180, null);
            } else {
                // Replace only the lit rightmost socket with its dark neighbour.
                g.copyArea(2210, 115, 34, 65, 34, 0);
            }
        } else if (view == View.COVERED || view == View.BLANK) {
            g.setColor(Color.BLACK);
            if (view == View.BLANK) g.fillRect(0, 0, 2608, 240);
            else g.fillRect(original == first ? 325 : 2238, 115, 46, 70);
        }
        g.dispose();
        g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(hud, 0, 0, w, h / 5, null);
        if (mirror) {
            // Players switch sides but the glyphs themselves are never reversed.
            g.setClip(0, h / 12, w, h / 5);
            g.drawImage(hud, w, 0, -w, h / 5, null);
        }
        g.dispose();
        int left = 330 * h / 1200, right = 1640 * h / 1200, len = 650 * h / 1200;
        for (int y = 0; y < h / 5; y++) {
            pixels.position(y * stride);
            for (int x = 0; x < w; x++) {
                int src = x;
                if (swapNames && y < h / 12) {
                    if (x >= left && x < left + len) src += right - left;
                    if (x >= right && x < right + len) src -= right - left;
                }
                pixels.putInt((scaled.getRGB(src, y) << 8) | 255);
            }
        }
        pixels.rewind();
    }

    private void sample(long at, int left, int right, int self) {
        time = roundStart + at;
        ++frames;
        dots.read(pixels, w, h, stride, 4, 0, 0, 0, 100);
        check(dots.count[0] == left && dots.count[1] == right,
                "read " + dots.count[0] + "/" + dots.count[1] + ", expected " + left + "/" + right);
        for (int i = 0; i < 2; i++) timers[i].update(dots.count[i], time, true, true);
        mine = name.identify(pixels, w, h, stride, 4);
        check(mine == self, "identified " + mine + ", expected " + self);
    }

    private long opponentTime() {
        check(mine != -1, "opponent requested without a name match");
        return timers[1 - mine].remaining(time);
    }

    private void play(boolean full, boolean mirror, boolean swap) {
        // Use the same instances; only a confirmed round can cancel an active timer.
        BufferedImage input = full ? first : second;
        int changed = (full ? LEFT : RIGHT) ^ (mirror ? 1 : 0);
        int self = swap ? LEFT : RIGHT;
        int initial = full ? 4 : 1;
        paint(input, View.ORIGINAL, mirror, swap);
        for (int at : new int[]{0, 100}) {
            sample(at, changed == LEFT ? initial : 0, changed == RIGHT ? initial : 0, self);
        }
        check(timers[changed].count() == initial && opponentTime() == 0, "bad baseline");
        paint(input, View.COVERED, mirror, swap);
        for (int at : new int[]{200, 300}) {
            sample(at, changed == LEFT ? -1 : 0, changed == RIGHT ? -1 : 0, self);
        }
        check(timers[changed].count() == initial && timers[changed].remaining(time) == 0,
                "occlusion treated as a spend");
        paint(input, View.EMPTY, mirror, swap);
        sample(400, 0, 0, self);
        check(timers[changed].remaining(time) == 0, "started on a single frame");
        sample(500, 0, 0, self);
        check(timers[changed].count() == 0, "zero missed");
        check(timers[changed].remaining(time) == (full ? 0 : 14900), "wrong deadline");
        check(timers[1 - changed].remaining(time) == 0, "other timer was triggered");
        check(opponentTime() == (full || changed == self ? 0 : 14900), "wrong side displayed");
        paint(input, View.BLANK, mirror, swap);
        sample(600, -1, -1, -1);
        check(timers[changed].remaining(time) == (full ? 0 : 14800), "brief blank reset");
        sample(2400, -1, -1, -1);
        check(timers[changed].remaining(time) == (full ? 0 : 13000), "1.8 s blank lost timer");
        sample(3599, -1, -1, -1);
        check(timers[changed].count()==0 && timers[changed].remaining(time)==(full?0:11801),"grace cut short");
        sample(3600, -1, -1, -1);
        for (int i=0;i<timers.length;i++) {
            Cooldown cd=timers[i];
            check(cd.count()==-1 && cd.remaining(time)==(!full&&changed==i?11800:0), "wrong covered timer");
            cd.reset();
            check(cd.remaining(time)==0 && cd.count()==-1,"confirmed round reset");
        }
        roundStart = time + 100;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("ReplayTest first.jpg second.jpg");
        BufferedImage a = ImageIO.read(new File(args[0])), b = ImageIO.read(new File(args[1]));
        for (int height : new int[]{480, 540, 720, 1080}) {
            ReplayTest test = new ReplayTest(a, b, height);
            for (int mode = 0; mode < 8; mode++) {
                test.play((mode & 1) != 0, (mode & 2) != 0, (mode & 4) != 0);
            }
            System.out.println(test.w + "x" + height + ": 8 synthetic replays / " + test.frames
                    + " frames OK (1->0, 4->0, occlusion, blank, mirrored slots, name swap)");
        }
        System.out.println("ReplayTest OK: 32 synthetic replays from 2 still images");
    }
}
