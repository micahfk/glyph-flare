package app.glow;

/** One step of a light: a style (or nothing) per zone, plus a length. */
public final class Show implements Playable {
    /** Index matches Glyphs.ZONE_ORDER. */
    public final Style[] styles = new Style[Glyphs.ZONE_ORDER.length];
    /** 0 short, 1 medium, 2 long. */
    public int length = 1;

    public int reps() { return length == 0 ? 1 : length == 1 ? 2 : 4; }

    public static Show uniform(Style s, int length) {
        Show sh = new Show();
        for (int zone : Glyphs.BASE_ZONES) {
            boolean ok = false;
            for (Style allowed : Style.forZone(zone)) if (allowed == s) ok = true;
            sh.styles[Person.zoneIndex(zone)] = ok ? s : Style.GLOW;
        }
        sh.length = length;
        return sh;
    }

    public Show copy() {
        Show c = new Show();
        System.arraycopy(styles, 0, c.styles, 0, styles.length);
        c.length = length;
        return c;
    }

    public Style style(int zone) { return styles[Person.zoneIndex(zone)]; }
    public void setStyle(int zone, Style s) { styles[Person.zoneIndex(zone)] = s; }

    /** Lit zones as a bit mask. */
    public int zones() {
        int m = 0;
        for (int i = 0; i < styles.length; i++) if (styles[i] != null) m |= Glyphs.ZONE_ORDER[i];
        return m;
    }

    @Override public int durationMs() {
        int d = 0;
        for (Style s : styles) if (s != null) d = Math.max(d, s.durationMs(reps()));
        return d;
    }

    public boolean isEmpty() {
        for (Style s : styles) if (s != null) return false;
        return true;
    }

    /** "Ring heartbeat · Dot breathe" */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < styles.length; i++) {
            if (styles[i] == null) continue;
            int zone = Glyphs.ZONE_ORDER[i];
            if (sb.length() > 0) sb.append(" · ");
            sb.append(Glyphs.zoneName(zone)).append(" ").append(styles[i].labelFor(zone).toLowerCase());
        }
        return sb.length() == 0 ? "No lights" : sb.toString();
    }

    /** Same design (used to keep suggestions distinct). */
    public String signature() {
        StringBuilder sb = new StringBuilder();
        for (Style s : styles) sb.append(s == null ? "-" : s.name()).append(',');
        return sb.toString();
    }

    @Override public float[] frame(long t, float[] out) {
        if (out == null || out.length != Glyphs.CHANNELS) out = new float[Glyphs.CHANNELS];
        java.util.Arrays.fill(out, 0f);
        int reps = reps();
        for (int z = 0; z < styles.length; z++) {
            Style s = styles[z];
            if (s == null) continue;
            int zone = Glyphs.ZONE_ORDER[z];
            int[] ch = Glyphs.zoneChannels(zone);
            for (int i = 0; i < ch.length; i++) {
                out[ch[i]] = Math.max(out[ch[i]], Math.min(1f, s.level(zone, i, ch.length, t, reps)));
            }
        }
        return out;
    }
}
