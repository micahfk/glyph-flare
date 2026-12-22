package app.glow;

import java.util.ArrayList;
import java.util.List;

/** Channel layout of the Nothing Phone (2) Glyph Interface (indices from Nothing's Glyph Developer Kit). */
public final class Glyphs {
    private Glyphs() {}

    public static final int A1 = 0, A2 = 1, B1 = 2;
    public static final int C1_FIRST = 3;   // C1_1 (bottom right of the arc) .. C1_16 (top left) = 3..18
    public static final int C1_COUNT = 16;
    public static final int C2 = 19, C3 = 20, C4 = 21, C5 = 22, C6 = 23;
    public static final int E1 = 24;
    public static final int D1_FIRST = 25;  // D1_1 (bottom) .. D1_8 (top) = 25..32
    public static final int D1_COUNT = 8;
    public static final int CHANNELS = 33;

    // Zones the user can pick, as bit flags.
    public static final int ZONE_CAMERA = 1;   // A
    public static final int ZONE_SLASH = 2;    // B
    public static final int ZONE_RING = 4;     // C, the whole ring
    public static final int ZONE_STRIP = 8;    // D
    public static final int ZONE_DOT = 16;     // E
    // The ring's six physical pieces, each its own area.
    public static final int ZONE_RING_TOP = 32;     // C1, top-right arc, 16 lights
    public static final int ZONE_RING_UL = 64;      // C2, upper-left arc
    public static final int ZONE_RING_LEFT = 128;   // C3, left bar
    public static final int ZONE_RING_BL = 256;     // C4, bottom-left arc
    public static final int ZONE_RING_BR = 512;     // C5, bottom-right arc
    public static final int ZONE_RING_RIGHT = 1024; // C6, right bar
    // The camera outline's two lights.
    public static final int ZONE_CAM_TOP = 2048;    // A1
    public static final int ZONE_CAM_BOTTOM = 4096; // A2
    public static final int ALL_ZONES = 31;

    public static final int[] ZONE_ORDER = {ZONE_CAMERA, ZONE_SLASH, ZONE_RING, ZONE_STRIP, ZONE_DOT,
            ZONE_RING_TOP, ZONE_RING_UL, ZONE_RING_LEFT, ZONE_RING_BL, ZONE_RING_BR, ZONE_RING_RIGHT,
            ZONE_CAM_TOP, ZONE_CAM_BOTTOM};
    /** The five big areas (used when one style should cover the whole back). */
    public static final int[] BASE_ZONES = {ZONE_CAMERA, ZONE_SLASH, ZONE_RING, ZONE_STRIP, ZONE_DOT};

    public static String zoneName(int zone) {
        switch (zone) {
            case ZONE_CAMERA: return "Whole camera";
            case ZONE_CAM_TOP: return "Camera top";
            case ZONE_CAM_BOTTOM: return "Camera bottom";
            case ZONE_SLASH: return "Slash";
            case ZONE_RING: return "Whole ring";
            case ZONE_STRIP: return "Strip";
            case ZONE_DOT: return "Dot";
            case ZONE_RING_TOP: return "Top arc";
            case ZONE_RING_UL: return "Upper-left arc";
            case ZONE_RING_LEFT: return "Left bar";
            case ZONE_RING_BL: return "Bottom-left arc";
            case ZONE_RING_BR: return "Bottom-right arc";
            case ZONE_RING_RIGHT: return "Right bar";
        }
        return "";
    }

    /** Stable key for saving (kept as "Ring" for the whole ring so older saves still load). */
    public static String zoneKey(int zone) {
        if (zone == ZONE_RING) return "Ring";
        if (zone == ZONE_CAMERA) return "Camera";
        return zoneName(zone);
    }

    public static boolean zoneContains(int zone, int channel) {
        for (int c : zoneChannels(zone)) if (c == channel) return true;
        return false;
    }

    /** True if any zone in the mask lights this channel. */
    public static boolean maskContains(int mask, int channel) {
        for (int z : ZONE_ORDER) if ((mask & z) != 0 && zoneContains(z, channel)) return true;
        return false;
    }

    public static String describeZones(int mask) {
        if (mask == ALL_ZONES) return "Whole back";
        StringBuilder sb = new StringBuilder();
        for (int z : ZONE_ORDER) {
            if ((mask & z) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(zoneName(z));
            }
        }
        return sb.length() == 0 ? "No lights" : sb.toString();
    }

    public static int[] zoneChannels(int zone) {
        switch (zone) {
            case ZONE_CAMERA: return new int[]{A1, A2};
            case ZONE_SLASH: return new int[]{B1};
            case ZONE_RING: return range(C1_FIRST, C6 + 1);
            case ZONE_STRIP: return range(D1_FIRST, D1_FIRST + D1_COUNT);
            case ZONE_DOT: return new int[]{E1};
            case ZONE_RING_TOP: return range(C1_FIRST, C1_FIRST + C1_COUNT);
            case ZONE_RING_UL: return new int[]{C2};
            case ZONE_CAM_TOP: return new int[]{A1};
            case ZONE_CAM_BOTTOM: return new int[]{A2};
            case ZONE_RING_LEFT: return new int[]{C3};
            case ZONE_RING_BL: return new int[]{C4};
            case ZONE_RING_BR: return new int[]{C5};
            case ZONE_RING_RIGHT: return new int[]{C6};
        }
        return new int[0];
    }

    public static int[] channelsFor(int mask) {
        List<Integer> out = new ArrayList<>();
        for (int z : ZONE_ORDER) {
            if ((mask & z) != 0) for (int c : zoneChannels(z)) out.add(c);
        }
        return toArray(out);
    }

    /** The ring in travel order: C1_1..C1_16 then C2..C6. */
    public static int[] ringOrder() {
        return range(C1_FIRST, C6 + 1);
    }

    public static int zoneOf(int channel) {
        if (channel == A1 || channel == A2) return ZONE_CAMERA;
        if (channel == B1) return ZONE_SLASH;
        if (channel >= C1_FIRST && channel <= C6) return ZONE_RING;
        if (channel == E1) return ZONE_DOT;
        return ZONE_STRIP;
    }

    static int[] range(int from, int toExclusive) {
        int[] r = new int[toExclusive - from];
        for (int i = 0; i < r.length; i++) r[i] = from + i;
        return r;
    }

    static int[] toArray(List<Integer> list) {
        int[] r = new int[list.size()];
        for (int i = 0; i < r.length; i++) r[i] = list.get(i);
        return r;
    }
}
