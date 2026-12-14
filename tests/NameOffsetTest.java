package cn.qike.dou;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.imageio.ImageIO;

/** Desktop regression for independent search bands and drag-to-learn. Supply two 2608x1200 JPGs. */
public final class NameOffsetTest {
    private static final int LX = -45, LY = 80, RX = 40, RY = 100;
    private static void check(boolean pass, String what) {
        if (!pass) throw new AssertionError(what);
    }
    private static NameReader calibrated(String mask) {
        return new NameReader(mask, LX, LY, RX, RY);
    }
    private static final class Frame {
        final ByteBuffer b;
        final int w, h, stride;
        final float scale;
        Frame(BufferedImage original, int height) {
            h = height;
            scale = h / 1200f;
            w = Math.round(2608 * scale);
            stride = w * 4 + 16;
            BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            for (int side = 0; side < 2; side++) {
                int dx = Math.round((side == 0 ? LX : RX) * scale);
                int dy = Math.round((side == 0 ? LY : RY) * scale);
                g.setClip(side * w / 2, 0, w / 2, h);
                g.drawImage(original, dx, dy, w, h, null);
            }
            g.dispose();
            // Nonzero starting position, row padding and zero alpha exercise the live buffer contract.
            b = ByteBuffer.allocateDirect(stride * h + 11).order(ByteOrder.LITTLE_ENDIAN);
            for (int y = 0; y < h / 4; y++) {
                b.position(11 + y * stride);
                for (int x = 0; x < w; x++) {
                    int c = img.getRGB(x, y);
                    b.put((byte)(c >>> 16)).put((byte)(c >>> 8)).put((byte)c).put((byte)0);
                }
            }
            b.position(11);
        }
        int id(NameReader r) { return r.identify(b, w, h, stride, 4); }
        String box(NameReader r, int side, float x, float y, float width, float height) {
            float dx = (side == 0 ? LX : RX), dy = (side == 0 ? LY : RY);
            return r.learnBox(b, w, h, stride, 4, side, (x + dx) * scale, (y + dy) * scale,
                    width * scale, height * scale);
        }
        void copyRight(boolean blankOriginal) {
            for (int y = 0; y < h / 4; y++) {
                int src = 11 + y * stride + 4 * Math.round((1740 + RX) * scale);
                int dst = 11 + (y + Math.round((LY - RY) * scale)) * stride + 4 * Math.round((320 + LX) * scale);
                if (dst < 11) continue;
                for (int j = 0; j < 4 * Math.round(560 * scale); j++) {
                    b.put(dst + j, b.get(src + j));
                    if (blankOriginal) b.put(src + j, (byte)0);
                }
            }
        }
    }

    public static void main(String[] paths) throws Exception {
        check(paths.length > 0, "Supply the two original screenshot files");
        String learned = "", partial = "", left = "";
        String fixture=TestName.from(ImageIO.read(new File(paths[0])));
        for (String path : paths) {
            BufferedImage img = ImageIO.read(new File(path));
            for (int height : new int[] {1200, 900, 720, 600, 540, 480, 448, 360}) {
                Frame f = new Frame(img, height);
                NameReader r = calibrated(fixture);
                check(f.id(new NameReader(fixture)) == -1, "unshifted reader should miss");
                check(f.id(r) == 1 && r.templateWidth() == 98, "preset h=" + height);
                check(Math.abs(r.matchX[1] - (2012 + RX) * f.scale) <= 5 &&
                        Math.abs(r.matchY[1] - (45 + RY) * f.scale) <= 4, "reported position");
                String mine = f.box(r, 1, 2012, 44, 245, 43);
                String part = f.box(r, 1, 2061, 43, 144, 44);
                String other = f.box(r, 0, 675, 40, 170, 49);
                check(!mine.isEmpty() && !part.isEmpty() && !other.isEmpty(), "drag crop h=" + height);
                check(calibrated(mine).templateWidth() == 98, "reported width");
                if (learned.isEmpty()) { learned = mine; partial = part; left = other; }
                check(f.id(calibrated(learned)) == 1 && f.id(calibrated(partial)) == 1
                        && f.id(calibrated(left)) == 0, "independent offsets h=" + height);
                check(f.id(new NameReader(fixture, LX, LY, RX, 0)) == -1, "independent right offset");
                check(f.id(new NameReader(left, LX, 0, RX, RY)) == -1, "independent left offset");
                check(f.box(r, 1, 610, 40, 180, 45).isEmpty(), "wrong side");
                check(f.box(r, 1, 2012, 20, 180, 5).isEmpty(), "flat selection");
                check(f.box(r, 0, 680, 42, 16, 48).isEmpty(), "too narrow");
                check(f.box(r, 1, 2012, 242, 190, 44).isEmpty(), "outside band");
                check(f.box(r, 1, Float.NaN, 40, 180, 44).isEmpty(), "invalid coordinates");
                check(f.id(new NameReader(fixture, 0, Integer.MIN_VALUE, Integer.MAX_VALUE, 0)) == -1,
                        "oversized offset");
                check(f.b.position() == 11, "caller position preserved");
                if (height == 1200) {
                    check(!r.learn(f.b, f.w, f.h, f.stride, 4, 1, 6).isEmpty(), "shifted auto learn");
                }
                f.copyRight(false);
                check(f.id(calibrated(learned)) == -1, "tie");
                check(f.box(r, 1, 2012, 44, 245, 43).isEmpty(), "ambiguous learning");
                f.copyRight(true);
                check(f.id(calibrated(learned)) == 0, "switched left h=" + height);
                check(f.box(r, 1, 2012, 44, 245, 43).isEmpty(), "blank crop");
                System.out.printf("h=%d mask=%d subset=%d left=%d%n", height, mine.length()/4,
                        part.length()/4, other.length()/4);
            }
        }
        NameReader blankReader = new NameReader("");
        ByteBuffer zero = ByteBuffer.allocate(960 * 480 * 4);
        check(blankReader.identify(zero, 960, 480, 3840, 4) == -1 &&
                blankReader.matchX[0] == -1 && blankReader.matchY[1] == -1, "blank match");
        check(blankReader.learnBox(zero, 960, 480, 3840, 4, 1, 670, 18, 80, 16).isEmpty(), "black");
        java.util.Arrays.fill(zero.array(), (byte)255);
        check(blankReader.learnBox(zero, 960, 480, 3840, 4, 1, 670, 18, 80, 16).isEmpty(), "white");
        System.out.println("NameOffsetTest passed.");
    }
}
