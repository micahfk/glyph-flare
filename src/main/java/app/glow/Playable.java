package app.glow;

/** Anything that can be shown on the Glyphs: brightness per channel over time. */
public interface Playable {
    int durationMs();
    /** Brightness 0..1 of every channel at time t (ms). Reuses out when it has the right size. */
    float[] frame(long t, float[] out);
}
