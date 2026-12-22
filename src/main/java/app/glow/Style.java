package app.glow;

/** How one zone glows. Brightness is computed per channel over time, so zones can mix freely. */
public enum Style {
    HEARTBEAT("Heartbeat", "A short beat, then a long one."),
    BREATHE("Breathe", "A slow, soft fade in and out."),
    DOUBLE("Double tap", "Two quick taps, like a knock."),
    FLASH("Flash", "Bright, fast blinks. Hard to miss."),
    GLOW("Glow", "Fades up, holds, fades away."),
    FADE("Fade", "Pops on, then melts away."),
    MOTION("Motion", "Moves across the segments."),
    SPARKLE("Sparkle", "Random twinkles across the segments.");

    public final String label;
    public final String description;

    Style(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public static Style from(String name) {
        if (name == null) return null;
        try { return Style.valueOf(name); } catch (IllegalArgumentException e) { return null; }
    }

    /** Styles offered for a zone. Single-light zones can't move or sparkle. */
    public static Style[] forZone(int zone) {
        if (Glyphs.zoneChannels(zone).length == 1) {
            return new Style[]{HEARTBEAT, BREATHE, DOUBLE, FLASH, GLOW, FADE};
        }
        if (zone == Glyphs.ZONE_CAMERA) {
            return new Style[]{HEARTBEAT, BREATHE, DOUBLE, FLASH, GLOW, FADE, MOTION};
        }
        return values();
    }

    public String labelFor(int zone) {
        if (this != MOTION) return label;
        switch (zone) {
            case Glyphs.ZONE_RING: return "Orbit";
            case Glyphs.ZONE_RING_TOP: return "Sweep";
            case Glyphs.ZONE_STRIP: return "Rise";
            case Glyphs.ZONE_CAMERA: return "Ping-pong";
        }
        return label;
    }

    public String descriptionFor(int zone) {
        if (this != MOTION) return description;
        switch (zone) {
            case Glyphs.ZONE_RING: return "A light races around the ring.";
            case Glyphs.ZONE_RING_TOP: return "A light sweeps along the 16 lights of the top arc.";
            case Glyphs.ZONE_STRIP: return "The strip fills up like a meter.";
            case Glyphs.ZONE_CAMERA: return "Bounces between the two camera lights.";
        }
        return description;
    }

    /** Length of the effect in ms. reps: 1 short, 2 medium, 4 long. */
    public int durationMs(int reps) {
        switch (this) {
            case HEARTBEAT: return 1300 * 2 * reps;
            case BREATHE: return 2000 * 2 * reps;
            case DOUBLE: return 1100 * 2 * reps;
            case FLASH: return 320 * 4 * reps;
            case GLOW: return 1800 * reps + 500;
            case FADE: return 1400 * 2 * reps;
            case MOTION: return 900 * 2 * reps;
            case SPARKLE: return 1500 * reps;
        }
        return 0;
    }

    /**
     * Brightness 0..1 of segment i (of n in this zone, in travel order) at time t.
     */
    public float level(int zone, int i, int n, long t, int reps) {
        if (t < 0 || t >= durationMs(reps)) return 0f;
        switch (this) {
            case HEARTBEAT: {
                long c = t % 1300;
                return pulse(c, 0, 110) + pulse(c, 250, 500);
            }
            case BREATHE: {
                long c = t % 2000;
                if (c >= 1800) return 0f;
                double s = Math.sin(Math.PI * c / 1800.0);
                return (float) (s * s);
            }
            case DOUBLE: {
                long c = t % 1100;
                return pulse(c, 0, 120) + pulse(c, 240, 360);
            }
            case FLASH:
                return (t % 320) < 160 ? 1f : 0f;
            case GLOW: {
                int d = durationMs(reps);
                if (t < 250) return t / 250f;
                if (t > d - 250) return (d - t) / 250f;
                return 1f;
            }
            case FADE: {
                long c = t % 1400;
                return (float) Math.exp(-c / 280.0);
            }
            case MOTION:
                return motion(zone, i, n, t);
            case SPARKLE: {
                long bucket = t / 90;
                long h = (bucket * 73856093L) ^ (i * 19349663L) ^ (zone * 83492791L);
                h ^= (h >>> 13);
                h *= 0x5bd1e995L;
                h ^= (h >>> 15);
                boolean on = Math.floorMod(h, 4L) == 0;
                float tail = 1f - (t % 90) / 180f;
                return on ? tail : 0f;
            }
        }
        return 0f;
    }

    private static float pulse(long c, int from, int to) {
        if (c < from || c >= to) return 0f;
        long in = c - from, out = to - c;
        float edge = Math.min(1f, Math.min(in, out) / 30f);
        return edge;
    }

    private static float motion(int zone, int i, int n, long t) {
        if (zone == Glyphs.ZONE_CAMERA) {
            long c = t % 500;
            return (i == 0) == (c < 250) ? 1f : 0f;
        }
        if (zone == Glyphs.ZONE_STRIP) {
            long c = t % 900;
            if (c < 560) {
                float fill = c / 560f * n;
                return i < fill ? 1f : 0f;
            }
            if (c < 760) return 1f;
            return 1f - (c - 760) / 140f;
        }
        if (zone == Glyphs.ZONE_RING_TOP) {
            // Sweep across the arc and back.
            long c = t % 900;
            float pos = c < 450 ? c / 450f * (n - 1) : (900 - c) / 450f * (n - 1);
            float d = Math.abs(pos - i);
            return d > 3 ? 0f : 1f - d / 3f;
        }
        // Ring: a head with a fading tail, one lap per 900 ms.
        float head = (t % 900) / 900f * n;
        float d = head - i;
        if (d < 0) d += n;
        if (d > 5) return 0f;
        return Math.max(0f, 1f - d / 5f);
    }
}
