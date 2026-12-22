package app.glow;

/**
 * Where each Glyph sits on the back of the Phone (2), traced from Nothing's official channel diagram.
 * Units: phone width = 1. Angles in degrees, 0 = 3 o'clock, positive = clockwise (screen coordinates).
 * Pure Java so it can be rendered off-device too.
 */
public final class GlyphGeometry {
    private GlyphGeometry() {}

    public static final float W = 1f, H = 2.13f;

    /** The "ring" is a circle wider than the phone, flattened into straight bars on the left and right. */
    public static final float RING_CX = 0.5f, RING_CY = 1.064f, RING_R = 0.534f;
    public static final float BAR_LEFT_X = 0.068f, BAR_RIGHT_X = 0.932f;

    /** Camera surround pill: left, top, right, bottom, corner radius. */
    public static final float[] CAMERA = {0.086f, 0.087f, 0.300f, 0.503f, 0.107f};
    /**
     * The surround's two lights aren't equal halves. A1 runs from low on the left side, over the top, to the
     * right side. A2 starts lower on the right side and curls under to the bottom left. That leaves a break
     * on the right, level with the space between the lenses, and a longer one at the lower left.
     * Ends are pulled in slightly because the lines are drawn with round caps.
     */
    public static final float A1_LEFT_END = 0.319f, A1_ARC_SWEEP = 171f;
    public static final float A2_RIGHT_START = 0.312f, A2_ARC_SWEEP = 116f;
    public static final float[][] LENSES = {{0.19f, 0.19f, 0.07f}, {0.19f, 0.39f, 0.07f}};

    /** A shape: kind ARC (cx, cy, r, start, sweep), LINE (x1, y1, x2, y2), DOT (x, y) or PILL_TOP / PILL_BOTTOM. */
    public static final int ARC = 0, LINE = 1, DOT = 2, PILL_TOP = 3, PILL_BOTTOM = 4;

    public static final class Shape {
        public final int kind;
        public final float[] v;
        Shape(int kind, float... v) { this.kind = kind; this.v = v; }
    }

    public static Shape[] shapes() {
        Shape[] s = new Shape[Glyphs.CHANNELS];
        s[Glyphs.A1] = new Shape(PILL_TOP);
        s[Glyphs.A2] = new Shape(PILL_BOTTOM);
        s[Glyphs.B1] = new Shape(LINE, 0.863f, 0.137f, 0.671f, 0.359f);

        // C1: top-right arc, C1_1 at its right end (-37°) to C1_16 at its left end (-100°).
        float from = -37f, to = -100f, seg = (from - to) / Glyphs.C1_COUNT;
        for (int k = 0; k < Glyphs.C1_COUNT; k++) {
            float end = from - k * seg;
            s[Glyphs.C1_FIRST + k] = new Shape(ARC, RING_CX, RING_CY, RING_R, end - seg + 0.6f, seg - 1.2f);
        }
        s[Glyphs.C2] = new Shape(ARC, RING_CX, RING_CY, RING_R, -142f, 28f);     // upper left arc
        s[Glyphs.C3] = new Shape(LINE, BAR_LEFT_X, 0.82f, BAR_LEFT_X, 1.064f);  // left bar
        s[Glyphs.C4] = new Shape(ARC, RING_CX, RING_CY, RING_R, 81f, 60f);       // bottom left arc
        s[Glyphs.C5] = new Shape(ARC, RING_CX, RING_CY, RING_R, 36f, 30f);       // bottom right arc
        s[Glyphs.C6] = new Shape(LINE, BAR_RIGHT_X, 1.064f, BAR_RIGHT_X, 1.26f); // right bar

        // D1: vertical strip under the ring, D1_1 at the bottom.
        float top = 1.726f, bottom = 1.974f, h = (bottom - top) / Glyphs.D1_COUNT;
        for (int i = 0; i < Glyphs.D1_COUNT; i++) {
            float y1 = bottom - i * h, y2 = bottom - (i + 1) * h;
            s[Glyphs.D1_FIRST + i] = new Shape(LINE, 0.5f, y1 - 0.006f, 0.5f, y2 + 0.006f);
        }
        s[Glyphs.E1] = new Shape(DOT, 0.5f, 2.035f);
        return s;
    }

    private static final double[] PIECE_ANGLES = {-68.5, -128, 180, 111, 51, 5};
    private static final int[] PIECES = {Glyphs.ZONE_RING_TOP, Glyphs.ZONE_RING_UL, Glyphs.ZONE_RING_LEFT,
            Glyphs.ZONE_RING_BL, Glyphs.ZONE_RING_BR, Glyphs.ZONE_RING_RIGHT};

    /** Nearest ring piece to an angle (degrees, screen coordinates). */
    static int ringPiece(double angle) {
        int best = 0;
        double bestD = 999;
        for (int i = 0; i < PIECE_ANGLES.length; i++) {
            double dd = Math.abs(((angle - PIECE_ANGLES[i]) % 360 + 540) % 360 - 180);
            if (dd < bestD) { bestD = dd; best = i; }
        }
        return PIECES[best];
    }

    /** Which zone a tap at (x, y) in phone units lands on, or 0. */
    public static int hit(float x, float y) {
        if (x < 0.42f && y < 0.6f) {
            float[] c = CAMERA;
            // The lenses (inside the outline) = both lights; the outline itself = its top or bottom light.
            if (x > c[0] + 0.04f && x < c[2] - 0.04f && y > c[1] + 0.05f && y < c[3] - 0.05f) return Glyphs.ZONE_CAMERA;
            // Split in the middle of each break; the left one sits lower than the right one.
            float split = x < (c[0] + c[2]) / 2f ? 0.41f : 0.245f;
            return y < split ? Glyphs.ZONE_CAM_TOP : Glyphs.ZONE_CAM_BOTTOM;
        }
        if (x > 0.55f && y < 0.45f) return Glyphs.ZONE_SLASH;
        if (Math.abs(x - 0.5f) < 0.13f && y > 1.66f && y < 2.0f) return Glyphs.ZONE_STRIP;
        if (Math.abs(x - 0.5f) < 0.13f && y >= 2.0f) return Glyphs.ZONE_DOT;
        double d = Math.hypot(x - RING_CX, y - RING_CY);
        if (d < RING_R - 0.17) return Glyphs.ZONE_RING;  // the middle = the whole ring
        if (y > 0.45f && y < 1.66f && (Math.abs(d - RING_R) < 0.13 || x < 0.17f || x > 0.83f)) {
            return ringPiece(Math.toDegrees(Math.atan2(y - RING_CY, x - RING_CX)));
        }
        return 0;
    }
}
