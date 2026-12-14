package cn.qike.dou;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.Arrays;
import javax.imageio.ImageIO;

/**
 * Desktop JDK only. Pass the two source JPEGs in order (4/0 then 0/1).
 * Only in-memory test frames are produced. No screenshot is bundled.
 */
public final class DotTest {
    private static int tested, failed;
    private static final DotReader reader = new DotReader();

    static final class Frame {
        final ByteBuffer data;
        final int width, height, stride;

        Frame(BufferedImage source, int w, int h, boolean mirror, int xShift, int yShift) {
            width = w;
            height = h;
            stride = width * 4 + 40;
            int origin = 17;
            // The final row's trailing padding may be omitted by ImageReader.
            data = ByteBuffer.allocateDirect(origin + stride * height - 40);
            BufferedImage frame = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = frame.createGraphics();
            double s = Math.min(h, w * 9.0 / 16) / 1200;
            int sw = (int) Math.round(2608 * s), sh = (int) Math.round(1200 * s);
            int x = (w - sw) / 2 + (int) Math.round(xShift * s);
            int y = (h - sh) / 2 + (int) Math.round(yShift * s);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, mirror ? x + sw : x, y, mirror ? -sw : sw, sh, null);
            g.dispose();
            for (int row = 0; row < height; row++) {
                data.position(origin + row * stride);
                for (int col = 0; col < width; col++) {
                    int color = frame.getRGB(col, row);
                    data.putInt((color << 8) | 255);
                }
            }
            data.position(origin);
        }

        void read(int x, int y) {
            int origin = data.position();
            reader.read(data, width, height, stride, 4, x, y, y, 100);
            if (origin != data.position()) throw new AssertionError("Buffer moved");
        }

        void check(String label, int left, int right) {
            read(0, 0);
            expect(label + " " + width + "x" + height, left, right);
        }

        void fill(int rgba) {
            for (int i = data.position(); i < data.limit(); i += 4) data.putInt(i, rgba);
        }
    }

    static void expect(String label, int left, int right) {
        tested++;
        if (reader.count[0] != left || reader.count[1] != right) {
            failed++;
            System.err.println(label + " expected " + left + "/" + right
                    + " got " + Arrays.toString(reader.count)
                    + " y=" + reader.y[0] + "," + reader.y[4]);
        }
    }

    static void checkBackground(BufferedImage source, int height) {
        Frame f = new Frame(source, Math.round(2608f * height / 1200), height, false, 0, 0);
        for (int dy = 96; dy < 1010; dy += 17) {
            for (int dx = -100; dx < 2000; dx += 23) {
                f.read(dx, dy);
                expect("non-HUD x=" + dx + ", y=" + dy, -1, -1);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: cn.qike.dou.DotTest 4_0.jpg 0_1.jpg");
        BufferedImage a = ImageIO.read(new File(args[0]));
        BufferedImage b = ImageIO.read(new File(args[1]));
        for (int h : new int[]{240, 270, 288, 320, 360, 384, 400, 432, 480, 540, 600, 720,
                900, 1080, 1200}) {
            int w = Math.round(h * 2608f / 1200);
            new Frame(a, w, h, false, 0, 0).check("first", 4, 0);
            new Frame(b, w, h, false, 0, 0).check("second", 0, 1);
        }
        for (int w : new int[]{540, 640, 720, 780, 800, 850}) {
            new Frame(a, w, 360, true, 0, 0).check("mirror first", 0, 4);
            new Frame(b, w, 360, true, 0, 0).check("mirror second", 1, 0);
        }
        for (int h : new int[]{360, 720}) {
            checkBackground(a, h);
            checkBackground(b, h);
        }
        for (int h : new int[]{360, 480, 720}) {
            Frame jitteredA = new Frame(a, Math.round(2608f * h / 1200), h, false, 0, 0);
            Frame jitteredB = new Frame(b, Math.round(2608f * h / 1200), h, false, 0, 0);
            for (int x = -3; x <= 3; x++) {
                for (int y = -3; y <= 3; y++) {
                    jitteredA.read(x, y);
                    expect("first h=" + h + " offset " + x + "," + y, 4, 0);
                    jitteredB.read(x, y);
                    expect("second h=" + h + " offset " + x + "," + y, 0, 1);
                }
            }
        }
        Frame shifted = new Frame(b, 1304, 600, true, 18, 14);
        shifted.read(18, 14);
        expect("shift left", 1, -1);
        shifted.read(-18, 14);
        expect("shift right", -1, 0);

        // Simulate individual slot changes using the blue and empty samples
        // from the same normal frame. Also reject gaps in the fill order.
        Frame f = new Frame(b, 2608, 1200, false, 0, 0);
        for (int mask : new int[]{0, 1, 3, 7, 15, 5, 9, 1, 0}) {
            for (int k = 0; k < 4; k++) {
                int srcX = (mask & (1 << k)) != 0 ? 2261 : 2227;
                int dstX = 349 + Math.round(k * 33.6f);
                for (int row = 115; row < 180; row++) {
                    int base = f.data.position() + row * f.stride;
                    for (int dx = -16; dx <= 16; dx++) {
                        int rgba = f.data.getInt(base + (srcX - dx) * 4);
                        f.data.putInt(base + (dstX + dx) * 4, rgba);
                    }
                }
            }
            f.check("mask " + mask, (mask & (mask + 1)) == 0 ? Integer.bitCount(mask) : -1, 1);
        }
        Frame small = new Frame(b, 782, 360, false, 0, 0);
        small.check("benchmark input", 0, 1);
        for (int i = 0; i < 5000; i++) small.read(0, 0);
        long start = System.nanoTime();
        for (int i = 0; i < 30000; i++) small.read(0, 0);
        double micros = (System.nanoTime() - start) / 30000000.0;
        System.out.printf("Desktop reader only, excluding capture: %.2f us/frame%n", micros);
        for (int color : new int[]{0x000000ff, 0xffffffff, 0x1f335dff, 0xf2c343ff,
                0x68cff3ff, 0x289898ff}) {
            small.fill(color);
            small.check("solid " + Integer.toHexString(color), -1, -1);
        }
        reader.read(ByteBuffer.allocate(16), 640, 360, 2560, 4, 0, 0, 0, 100);
        expect("truncated", -1, -1);
        System.out.println("DotTest: " + (tested - failed) + "/" + tested + " passed.");
        if (failed > 0) throw new AssertionError(failed + " failures");
    }
}
