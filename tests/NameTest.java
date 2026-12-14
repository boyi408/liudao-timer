package cn.qike.dou;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

/**
 * Desktop-only test. Pass the two original 2608x1200 screenshots as arguments.
 * The left-side and tie cases are simulated by swapping/duplicating text bands in RAM.
 */
public final class NameTest {
    private static final class Frame {
        final int w, h, row;
        final ByteBuffer pixels;

        Frame(BufferedImage in, int height, Object interpolation) {
            h = height;
            w = (int) Math.round(in.getWidth() * (double) h / in.getHeight());
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, interpolation);
            g.drawImage(in, 0, 0, w, h, null);
            g.dispose();
            row = (w * 4 + 64) & ~63; // Includes padding even on an exact multiple.
            pixels = ByteBuffer.allocateDirect(h * row);
            // No need to transfer the rest of the frame.
            for (int y = 0; y < h / 8; y++) {
                pixels.position(y * row);
                for (int x = 0; x < w; x++) {
                    int c = img.getRGB(x, y);
                    // Ignore alpha even if the producer leaves it clear.
                    pixels.put((byte)(c >>> 16)).put((byte)(c >>> 8)).put((byte)c).put((byte)0);
                }
            }
            pixels.rewind();
        }

        int identify(NameReader r) {
            return r.identify(pixels, w, h, row, 4);
        }

        String learn(NameReader r, int side, int length) {
            return r.learn(pixels, w, h, row, 4, side, length);
        }

        void duplicateOrSwap(boolean swap) {
            // Copy order left-to-right without mirroring the letters.
            for (int y = 0; y < h / 8; y++) {
                int left = row * y + 4 * (330 * h / 1200);
                int right = row * y + 4 * (1640 * h / 1200);
                for (int i = 0; i < 4 * (650 * h / 1200); i++) {
                    byte old = pixels.get(left + i);
                    pixels.put(left + i, pixels.get(right + i));
                    if (swap) pixels.put(right + i, old);
                }
            }
        }
    }

    private static void require(boolean ok, String description) {
        if (!ok) throw new AssertionError(description);
    }

    public static void main(String[] paths) throws Exception {
        if (paths.length == 0) throw new IllegalArgumentException("Supply the two sample JPEG paths.");
        NameReader preset = new NameReader(TestName.from(ImageIO.read(new File(paths[0]))));
        NameReader learned = null, trainer = null;
        int sample=0;
        for (String path : paths) {
            sample++;
            BufferedImage original = ImageIO.read(new File(path));
            for (Object mode : new Object[] {RenderingHints.VALUE_INTERPOLATION_BILINEAR,
                    RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR}) {
                System.out.println("Sample " + sample + " / " + mode);
                for (int h : new int[] {1200,900,720,600,540,480,450,400,360}) {
                    Frame frame = new Frame(original, h, mode);
                    int right = frame.identify(preset);
                    int ls = preset.scores[0], rs = preset.scores[1];
                    frame.pixels.order(ByteOrder.LITTLE_ENDIAN);
                    require(frame.identify(preset) == right && ls == preset.scores[0]
                            && rs == preset.scores[1], "byte order");
                    String mine = frame.learn(preset, 1, 6);
                    String theirs = frame.learn(preset, 0, 4);
                    require(frame.learn(preset, 0, 6).isEmpty(), "wrong length");
                    if (learned == null && !mine.isEmpty()) learned = new NameReader(mine);
                    if (trainer == null && !theirs.isEmpty()) trainer = new NameReader(theirs);
                    int m = learned == null ? -1 : frame.identify(learned);
                    int t = trainer == null ? -1 : frame.identify(trainer);
                    int self = mine.isEmpty() ? -1 : frame.identify(new NameReader(mine));
                    int other = theirs.isEmpty() ? -1 : frame.identify(new NameReader(theirs));
                    frame.duplicateOrSwap(true);
                    int left = frame.identify(preset);
                    frame.duplicateOrSwap(true);
                    frame.duplicateOrSwap(false);
                    int tie = frame.identify(preset);
                    System.out.printf("h=%d preset=%2d/%2d  side=%d swap=%d tie=%d(%d/%d)  local=%d/%d  cross=%d/%d mask=%d/%d%n",
                            h, ls, rs, right, left, tie, preset.scores[0], preset.scores[1], self, other, m, t, mine.length()/4, theirs.length()/4);
                    require(right == 1 && left == 0 && tie == -1, "preset h=" + h);
                    require(self == 1 && other == 0, "learn h=" + h);
                    require(m == 1 && t == 0, "reusing template h=" + h);
                }
            }
        }
        ByteBuffer blank = ByteBuffer.allocate(960 * 480 * 4);
        require(preset.identify(blank, 960, 480, 3840, 4) == -1, "blank");
        require(preset.learn(blank, 960, 480, 3840, 4, 0, 6).isEmpty(), "blank learn");
        require(new NameReader("invalid").identify(blank, 960, 480, 3840, 4) == -1, "invalid template");
        require(preset.identify(blank, 960, 480, 4096, 4) == -1, "short buffer");
        require(preset.identify(blank, 480, 960, 1920, 4) == -1, "portrait");
        System.out.println("NameReader checks passed.");
    }
}
