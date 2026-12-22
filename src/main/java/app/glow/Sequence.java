package app.glow;

import java.util.ArrayList;
import java.util.List;

/** Steps played one after another, with a short dark gap between them. */
public final class Sequence implements Playable {
    private static final int GAP_MS = 250;
    public final List<Show> steps = new ArrayList<>();

    public Sequence(List<Show> steps) {
        for (Show s : steps) if (!s.isEmpty()) this.steps.add(s);
    }

    public boolean isEmpty() { return steps.isEmpty(); }

    @Override public int durationMs() {
        int d = 0;
        for (Show s : steps) d += s.durationMs();
        return d + Math.max(0, steps.size() - 1) * GAP_MS;
    }

    @Override public float[] frame(long t, float[] out) {
        if (out == null || out.length != Glyphs.CHANNELS) out = new float[Glyphs.CHANNELS];
        long at = t;
        for (Show s : steps) {
            int d = s.durationMs();
            if (at < d) return s.frame(at, out);
            at -= d + GAP_MS;
            if (at < 0) break;   // in the gap
        }
        java.util.Arrays.fill(out, 0f);
        return out;
    }
}
