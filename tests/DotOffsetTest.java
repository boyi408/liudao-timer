package cn.qike.dou;

import java.nio.ByteBuffer;

/** Standalone desktop checks with synthetic blue diamonds, no game images needed. */
public final class DotOffsetTest {
    private static final int WIDTH = 2608, HEIGHT = 1200, STRIDE = WIDTH * 4 + 12;
    private final ByteBuffer frame = ByteBuffer.allocate(STRIDE * HEIGHT);
    private final DotReader reader = new DotReader();
    private int checks;

    private void check(boolean pass, String label) {
        if (!pass) throw new AssertionError(label);
        checks++;
    }

    private void row(int side, int inward, int y, int spacing, int count) {
        int dir = side == 0 ? 1 : -1;
        int origin = side == 0 ? 349 : 2261;
        for (int cy = 75; cy < 220; cy++) {
            for (int cx = origin - 250; cx < origin + 250; cx++)
                frame.putInt(cy * STRIDE + cx * 4, 0);
        }
        if (count < 0) return;
        for (int slot = 0; slot < 4; slot++) {
            int x = origin + dir * inward;
            float center = x + dir * slot * 33.6f * spacing / 100;
            for (int dy = -14; dy <= 14; dy++) {
                for (int dx = -17; dx <= 17; dx++) {
                    int color = Math.abs(dx) + Math.abs(dy) <= 9
                            ? slot < count ? 0xb4f2fbff : 0x1c335dff
                            : 0x2a7188ff;
                    frame.putInt((y + dy) * STRIDE + ((int) center + dx) * 4, color);
                }
            }
        }
    }

    private void read(int lx, int ly, int ls, int rx, int ry, int rs, int left, int right) {
        reader.read(frame, WIDTH, HEIGHT, STRIDE, 4, lx, ly, ls, rx, ry, rs);
        check(reader.count[0] == left && reader.count[1] == right,
                "expected " + left + "/" + right + " got " + reader.count[0] + "/" + reader.count[1]);
    }

    private void verify() {
        row(0, 48, 166, 125, 2);
        row(1, -42, 114, 75, 1);
        read(48, 28, 125, -42, -24, 75, 2, 1);
        check(Math.abs(reader.x[3] - reader.x[0] - 126f) < .01f, "left spacing");
        check(Math.abs(reader.x[4] - reader.x[7] - 75.6f) < .01f, "right spacing");
        check(reader.y[0] == 166 && reader.y[4] == 114, "independent y");
        read(48, 28, 125, -42, -24, 0, 2, -1);
        read(48, 28, 0, -42, -24, 75, -1, 1);

        // A shifted automatic side needs the wide search. Covering its row for
        // one sample must keep the last guide position while the other is tuned.
        row(0, 20, 159, 100, 3);
        read(0, 0, 100, -42, -24, 75, 3, 1);
        float x = reader.x[0], y = reader.y[0];
        check(x > 361 && y > 150, "left wide search");
        row(0, 0, 0, 100, -1);
        read(0, 0, 100, -41, -23, 75, -1, 1);
        check(reader.x[0] == x && reader.y[0] == y, "left tracking");
        row(0, 20, 159, 100, 0);
        read(0, 0, 100, -42, -24, 75, 0, 1);
        row(0, 48, 166, 125, 2);
        row(1, -20, 159, 100, 3);
        read(48, 28, 125, 0, 0, 100, 2, 3);
        x = reader.x[4];
        y = reader.y[4];
        check(x > 2273 && y > 150, "right wide search");
        row(1, 0, 0, 100, -1);
        read(47, 27, 125, 0, 0, 100, 2, -1);
        check(reader.x[4] == x && reader.y[4] == y, "right tracking");
        row(1, -20, 159, 100, 0);
        read(48, 28, 125, 0, 0, 100, 2, 0);

        row(0, 32, 116, 110, 1);
        row(1, 32, 160, 110, 2);
        reader.read(frame, WIDTH, HEIGHT, STRIDE, 4, 32, -22, 22, 110);
        check(reader.count[0] == 1 && reader.count[1] == 2, "legacy overload");
        System.out.println("DotOffsetTest passed: " + checks);
    }

    public static void main(String[] args) {
        new DotOffsetTest().verify();
    }
}
