package app.glow;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** A light rule: a person, a keyword, or a person + keyword. */
public final class Person {
    public String id = UUID.randomUUID().toString();
    public static final int PERSON = 0, KEYWORD = 1, BOTH = 2;
    /** PERSON, KEYWORD or BOTH (fires only when that person's message contains one of the words). */
    public int kind = PERSON;
    /** Words or phrases to look for (KEYWORD and BOTH). */
    public List<String> words = new ArrayList<>();
    /** A person's name, or a keyword rule's label. */
    public String name = "";
    /** Other names a person shows up as. */
    public List<String> aliases = new ArrayList<>();
    public List<String> phones = new ArrayList<>();
    /** The light: one or more steps that play in order. Never empty. */
    public List<Show> steps = new ArrayList<>();
    public boolean untilSeen = false;
    /** Package names to listen to. Empty = every app. */
    public List<String> apps = new ArrayList<>();
    /** Also light up when their name appears in the notification's text, not just as the sender. */
    public boolean matchText = true;
    public boolean hasPerson() { return kind != KEYWORD; }
    public boolean hasWords() { return kind != PERSON; }
    /** Still light up during quiet hours. */
    public boolean breakQuiet = false;

    /** New people start with every light off; you pick each area yourself. */
    public Person() { steps.add(new Show()); }

    public static int zoneIndex(int zone) {
        for (int i = 0; i < Glyphs.ZONE_ORDER.length; i++) if (Glyphs.ZONE_ORDER[i] == zone) return i;
        return 0;
    }

    public Sequence show() { return new Sequence(steps); }

    /** Lit zones across all steps, as a bit mask. */
    public int zones() {
        int m = 0;
        for (Show s : steps) m |= s.zones();
        return m;
    }

    public String summary() {
        List<String> parts = new ArrayList<>();
        for (Show s : steps) if (!s.isEmpty()) parts.add(s.summary());
        if (parts.isEmpty()) return "No lights yet";
        if (parts.size() == 1) return parts.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append("  →  ");
            sb.append(i + 1).append(". ").append(parts.get(i));
        }
        return sb.toString();
    }

    public String filterSummary(int appCount) {
        String apps = this.apps.isEmpty() ? "Any app" : appCount == 1 ? "1 app" : appCount + " apps";
        StringBuilder sb = new StringBuilder(apps);
        if (hasWords()) sb.insert(0, (kind == BOTH ? "+ " : "") + "\"" + android.text.TextUtils.join("\", \"", words) + "\" · ");
        if (hasPerson()) sb.append(matchText ? " · name anywhere" : " · sender only");
        if (untilSeen) sb.append(" · until seen");
        if (breakQuiet) sb.append(" · ignores quiet hours");
        return sb.toString();
    }

    /** "Mom", "Keyword: Urgent" or "Mom + urgent" for lists and logs. */
    public String label() {
        if (kind == KEYWORD) return "Keyword: " + name;
        if (kind == BOTH) return name + " + " + (words.isEmpty() ? "?" : words.get(0) + (words.size() > 1 ? "…" : ""));
        return name;
    }

    public String initials() {
        String[] parts = name.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p.isEmpty()) continue;
            sb.appendCodePoint(Character.toUpperCase(p.codePointAt(0)));
            if (sb.length() >= 2) break;
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }

    private static JSONObject stepJson(Show s) throws JSONException {
        JSONObject o = new JSONObject();
        JSONObject st = new JSONObject();
        for (int i = 0; i < s.styles.length; i++) {
            if (s.styles[i] != null) st.put(Glyphs.zoneKey(Glyphs.ZONE_ORDER[i]), s.styles[i].name());
        }
        o.put("styles", st);
        o.put("length", s.length);
        return o;
    }

    private static Show stepFrom(JSONObject o) {
        Show s = new Show();
        JSONObject st = o.optJSONObject("styles");
        if (st != null) {
            for (int i = 0; i < Glyphs.ZONE_ORDER.length; i++) {
                s.styles[i] = Style.from(st.optString(Glyphs.zoneKey(Glyphs.ZONE_ORDER[i]), null));
            }
        }
        s.length = o.optInt("length", 1);
        return s;
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("aliases", new JSONArray(aliases));
        o.put("phones", new JSONArray(phones));
        JSONArray st = new JSONArray();
        for (Show s : steps) st.put(stepJson(s));
        o.put("steps", st);
        o.put("untilSeen", untilSeen);
        o.put("apps", new JSONArray(apps));
        o.put("matchText", matchText);
        o.put("kind", kind);
        o.put("words", new JSONArray(words));
        o.put("breakQuiet", breakQuiet);
        return o;
    }

    static Person fromJson(JSONObject o) {
        Person p = new Person();
        p.id = o.optString("id", p.id);
        p.name = o.optString("name", "");
        JSONArray a = o.optJSONArray("aliases");
        if (a != null) for (int i = 0; i < a.length(); i++) p.aliases.add(a.optString(i));
        JSONArray ph = o.optJSONArray("phones");
        if (ph != null) for (int i = 0; i < ph.length(); i++) p.phones.add(ph.optString(i));
        JSONArray st = o.optJSONArray("steps");
        p.steps.clear();
        if (st != null) {
            for (int i = 0; i < st.length(); i++) {
                JSONObject so = st.optJSONObject(i);
                if (so != null) p.steps.add(stepFrom(so));
            }
        } else {
            p.steps.add(stepFrom(o));   // saved before sequences existed: styles + length at top level
        }
        if (p.steps.isEmpty()) p.steps.add(new Show());
        p.untilSeen = o.optBoolean("untilSeen", false);
        JSONArray ap = o.optJSONArray("apps");
        if (ap != null) for (int i = 0; i < ap.length(); i++) p.apps.add(ap.optString(i));
        p.matchText = o.optBoolean("matchText", true);
        JSONArray w = o.optJSONArray("words");
        if (w != null) for (int i = 0; i < w.length(); i++) p.words.add(w.optString(i));
        if (o.has("kind")) {
            p.kind = o.optInt("kind", PERSON);
        } else if (o.optBoolean("keyword", false)) {
            // Saved by 2.0, when keyword rules kept their words in aliases.
            p.kind = KEYWORD;
            p.words.addAll(p.aliases);
            p.aliases.clear();
        }
        p.breakQuiet = o.optBoolean("breakQuiet", false);
        return p;
    }
}
