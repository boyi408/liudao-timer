package cn.qike.dou;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Desktop-only test for the two stills (37/52) and the 1280x592, 30 fps round clip.
 * java cn.qike.dou.RoundTest first.jpg second.jpg round.mp4 [python-with-cv2]
 * The decoder passes only small clock windows in memory. No media is written.
 */
public final class RoundTest {
    private final int h, w, row;
    private final ByteBuffer rgba;
    private final RoundReader reader = new RoundReader();
    private final BufferedImage top;

    private RoundTest(int height) {
        h = height;
        w = 2 * Math.round(640f * h / 592);
        row = 4 * w + 24;
        rgba = ByteBuffer.allocateDirect(11 + h * row - 24);
        top = new BufferedImage(w, h / 5, BufferedImage.TYPE_INT_RGB);
    }

    private void render(BufferedImage image, int dx, int dy) {
        Graphics2D g = top.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        if (image.getWidth() == 240) {
            int a = Math.round((520 + dx) * h / 592f), b = Math.round(dy * h / 592f);
            g.drawImage(image, a, b, Math.round(240 * h / 592f), Math.round(130 * h / 592f), null);
        } else g.drawImage(image, 0, 0, w, h, null);
        g.dispose();
        int radius = h / 8;
        for (int y = 0; y < top.getHeight(); y++) {
            rgba.position(11 + row * y + (w / 2 - radius) * 4);
            for (int x = w / 2 - radius; x < w / 2 + radius; x++) {
                rgba.putInt((top.getRGB(x, y) << 8) | 255);
            }
        }
        rgba.position(11);
    }

    private boolean start(long now) {
        boolean fired = reader.started(rgba, w, h, row, 4, now);
        if (rgba.position() != 11) throw new AssertionError("buffer moved");
        return fired;
    }

    private void expect(long now, boolean fired, String label) {
        if (start(now) != fired) throw new AssertionError(h + "px, " + label + " at " + now);
    }

    private void run(BufferedImage a, BufferedImage b, List<BufferedImage> clip) {
        render(a, 0, 0);
        expect(0, false, "37");
        expect(200, false, "37");
        render(b, 0, 0);
        expect(400, false, "52");
        expect(600, false, "52");
        // Repeat the clip without clearing the reader. Each pass should fire once.
        long now = 800;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < clip.size(); i++, now += 200) {
                render(clip.get(i), 0, 0);
                expect(now, i == 1, "clip frame " + i * 6);
            }
        }
        // Force repeated identical samples of every non-60 frame so even
        // isolated false positives cannot hide behind the debounce.
        for (int i = 7; i < clip.size(); i++) {
            reader.clear();
            render(clip.get(i), 0, 0);
            expect(0, false, "non-60");
            expect(200, false, "non-60 frame " + i * 6);
        }
        BufferedImage sixty = clip.get(2);
        // Simulate two hidden rows with a real clock crop and a live timer.
        reader.clear();
        Cooldown left=new Cooldown(),right=new Cooldown();
        for(int t=0;t<=8400;t+=80){
            left.update(t<160?1:t<320?0:-1,t,true,true);
            right.update(t<160?3:t<320?2:-1,t,true,true);
        }
        render(sixty,0,0);
        if(!RoundReader.watch(8480,240,80,left,right))throw new AssertionError("clock skipped under cover");
        expect(8480,false,"single 60 under cover");
        if(left.remaining(8480)!=6680||right.remaining(8480)!=6680)throw new AssertionError("premature reset");
        if(!start(8720))throw new AssertionError("missed confirmed 60 under cover");
        left.reset();right.reset();
        if(RoundReader.watch(8800,240,80,left,right)||left.count()!=-1||right.count()!=-1)
            throw new AssertionError("retained a clock after confirmed round");
        BufferedImage covered = new BufferedImage(240, 130, BufferedImage.TYPE_INT_RGB);
        BufferedImage fifty = new BufferedImage(240, 130, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = fifty.createGraphics();
        g.drawImage(sixty, 0, 0, null);
        g.setClip(0, 0, 128, 130);
        g.drawImage(clip.get(10), 0, 0, null); // "5" from 59 plus "0" from 60
        g.dispose();
        for (int[] shift : new int[][]{{0, 0}, {-8, 5}, {-15, 8}}) {
            reader.clear();
            render(fifty, shift[0], shift[1]);
            expect(0, false, "50");
            expect(200, false, "50");
            render(sixty, shift[0], shift[1]);
            expect(400, false, "first 60");
            expect(400, false, "duplicate");
            expect(1400, false, "stale 60");
            expect(1600, true, "confirmed 60");
            render(b, 0, 0);
            expect(1800, false, "one missed sample");
            render(sixty, shift[0], shift[1]);
            expect(2000, false, "held 60");
            expect(2200, false, "held 60");
            render(covered, 0, 0);
            for (int t = 2400; t <= 3200; t += 200) expect(t, false, "one-second occlusion");
            render(sixty, shift[0], shift[1]);
            expect(3400, false, "uncovered 60");
            expect(3600, false, "same round after flash");
            render(covered, 0, 0);
            for (int t = 3800; t <= 6200; t += 200) expect(t, false, "long intro flash");
            render(sixty, shift[0], shift[1]);
            for (int t = 6400; t <= 11000; t += 200) expect(t, false, "still the same 60");
            // Exercise the short-miss latch independently of the 9-second guard.
            render(covered, 0, 0);
            for (int t = 11200; t <= 12000; t += 200) expect(t, false, "late occlusion");
            render(sixty, shift[0], shift[1]);
            expect(12200, false, "late return");
            expect(12400, false, "late return confirmed");
            for (int f = 10; f <= 24; f++) {
                render(clip.get(f), shift[0], shift[1]);
                expect(12600 + 200 * (f - 10), false, "normal countdown");
            }
            render(sixty, shift[0], shift[1]);
            expect(15600, false, "new round pending");
            expect(15800, true, "new round after normal countdown");
            expect(28000, false, "HUD absent for >9 seconds");
            expect(28200, true, "new round after missing HUD");
        }
        System.out.println(h + "px: 37, 52, synthetic 50, 60 re-arm, two x "
                + clip.size() + " video samples OK");
    }

    private static List<BufferedImage> decode(String python, String path) throws Exception {
        String script = "import cv2,sys\n"
                + "c=cv2.VideoCapture(sys.argv[1])\n"
                + "assert c.isOpened() and (c.get(3),c.get(4),round(c.get(5)))==(1280,592,30)\n"
                + "i=0\n"
                + "while True:\n"
                + " ok,f=c.read()\n"
                + " if not ok: break\n"
                + " if i%6==0: sys.stdout.buffer.write(b'x'+f[:130,520:760].tobytes())\n"
                + " i+=1\n";
        Process process = new ProcessBuilder(python, "-c", script, path)
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        List<BufferedImage> images = new ArrayList<>();
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(process.getInputStream()))) {
            while (in.read() != -1) {
                BufferedImage image = new BufferedImage(240, 130, BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < 130; y++) for (int x = 0; x < 240; x++) {
                    int rgb = in.readUnsignedByte() | (in.readUnsignedByte() << 8) | (in.readUnsignedByte() << 16);
                    image.setRGB(x, y, rgb);
                }
                images.add(image);
            }
        }
        if (process.waitFor() != 0 || images.size() != 55) throw new AssertionError("video decode");
        return images;
    }

    public static void main(String[] args) throws Exception {
        if (args.length < 3) throw new IllegalArgumentException("RoundTest first.jpg second.jpg round.mp4 [python]");
        BufferedImage a = ImageIO.read(new File(args[0])), b = ImageIO.read(new File(args[1]));
        List<BufferedImage> clip = decode(args.length > 3 ? args[3] : "python", args[2]);
        for (int h : new int[]{320, 480, 540, 592, 720, 1080}) new RoundTest(h).run(a, b, clip);
        System.out.println("RoundTest OK");
    }
}
