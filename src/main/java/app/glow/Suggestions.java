package app.glow;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Ready-made designs, offered so each person can look different from everyone else. */
public final class Suggestions {
    private Suggestions() {}

    public static final class Idea {
        public final String name;
        public final Show show;
        Idea(String name, Object... zoneStyle) {
            this.name = name;
            show = new Show();
            for (int i = 0; i < zoneStyle.length; i += 2) show.setStyle((Integer) zoneStyle[i], (Style) zoneStyle[i + 1]);
        }
    }

    private static List<Idea> ideas() {
        List<Idea> l = new ArrayList<>();
        l.add(new Idea("Heartbeat ring", Glyphs.ZONE_RING, Style.HEARTBEAT));
        l.add(new Idea("Lighthouse", Glyphs.ZONE_RING, Style.MOTION, Glyphs.ZONE_DOT, Style.FLASH));
        l.add(new Idea("Meter", Glyphs.ZONE_STRIP, Style.MOTION, Glyphs.ZONE_CAMERA, Style.BREATHE));
        l.add(new Idea("Knock knock", Glyphs.ZONE_CAMERA, Style.DOUBLE, Glyphs.ZONE_SLASH, Style.DOUBLE));
        l.add(new Idea("Sparkler", Glyphs.ZONE_RING_TOP, Style.SPARKLE, Glyphs.ZONE_STRIP, Style.SPARKLE));
        l.add(new Idea("Calm", Glyphs.ZONE_RING, Style.BREATHE));
        l.add(new Idea("Siren", Glyphs.ZONE_RING_LEFT, Style.FLASH, Glyphs.ZONE_RING_RIGHT, Style.FLASH, Glyphs.ZONE_DOT, Style.FLASH));
        l.add(new Idea("Windshield", Glyphs.ZONE_RING_TOP, Style.MOTION, Glyphs.ZONE_SLASH, Style.FADE));
        l.add(new Idea("Ember", Glyphs.ZONE_DOT, Style.BREATHE, Glyphs.ZONE_STRIP, Style.FADE));
        l.add(new Idea("Ping-pong", Glyphs.ZONE_CAMERA, Style.MOTION, Glyphs.ZONE_RING_BL, Style.HEARTBEAT, Glyphs.ZONE_RING_BR, Style.HEARTBEAT));
        l.add(new Idea("Halo", Glyphs.ZONE_RING, Style.GLOW, Glyphs.ZONE_CAMERA, Style.GLOW));
        l.add(new Idea("Morse", Glyphs.ZONE_SLASH, Style.FLASH, Glyphs.ZONE_DOT, Style.DOUBLE, Glyphs.ZONE_RING_UL, Style.DOUBLE));
        return l;
    }

    /**
     * The next idea (starting after index {@code after}) that nobody else already uses.
     * Falls back to a random mix that is also unused.
     */
    public static Idea next(List<Person> others, String exceptId, int after) {
        List<String> used = new ArrayList<>();
        for (Person p : others) {
            if (p.id.equals(exceptId)) continue;
            for (Show s : p.steps) used.add(s.signature());
        }
        List<Idea> all = ideas();
        for (int k = 1; k <= all.size(); k++) {
            Idea idea = all.get(Math.floorMod(after + k, all.size()));
            if (!used.contains(idea.show.signature())) return idea;
        }
        Random r = new Random();
        int[] zones = Glyphs.ZONE_ORDER;
        for (int tries = 0; tries < 200; tries++) {
            Idea mix = new Idea("Mix " + (r.nextInt(900) + 100));
            for (int n = 0; n < 2 + r.nextInt(2); n++) {
                int z = zones[r.nextInt(zones.length)];
                Style[] ok = Style.forZone(z);
                mix.show.setStyle(z, ok[r.nextInt(ok.length)]);
            }
            if (!used.contains(mix.show.signature())) return mix;
        }
        return all.get(0);
    }

    public static int indexOf(String name) {
        List<Idea> all = ideas();
        for (int i = 0; i < all.size(); i++) if (all.get(i).name.equals(name)) return i;
        return -1;
    }
}
