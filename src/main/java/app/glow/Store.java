package app.glow;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** Saved settings: the people list and a few switches. */
public final class Store {
    private final SharedPreferences prefs;

    public Store(Context c) {
        prefs = c.getSharedPreferences("glow", Context.MODE_PRIVATE);
    }

    public List<Person> people() {
        List<Person> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("people", "[]"));
            for (int i = 0; i < arr.length(); i++) out.add(Person.fromJson(arr.getJSONObject(i)));
        } catch (JSONException ignored) {
        }
        return out;
    }

    /** Rules that involve a person (people and person + keyword), or keyword-only rules. */
    public List<Person> list(boolean keywordsOnly) {
        List<Person> out = new ArrayList<>();
        for (Person p : people()) if ((p.kind == Person.KEYWORD) == keywordsOnly) out.add(p);
        return out;
    }

    public void savePeople(List<Person> list) {
        JSONArray arr = new JSONArray();
        try {
            for (Person p : list) arr.put(p.toJson());
        } catch (JSONException ignored) {
        }
        prefs.edit().putString("people", arr.toString()).apply();
    }

    public Person find(String id) {
        for (Person p : people()) if (p.id.equals(id)) return p;
        return null;
    }

    public void upsert(Person person) {
        List<Person> list = people();
        boolean replaced = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id.equals(person.id)) { list.set(i, person); replaced = true; }
        }
        if (!replaced) list.add(person);
        savePeople(list);
    }

    public void remove(String id) {
        List<Person> list = people();
        for (int i = list.size() - 1; i >= 0; i--) if (list.get(i).id.equals(id)) list.remove(i);
        savePeople(list);
    }

    public boolean enabled() { return prefs.getBoolean("enabled", true); }
    public void setEnabled(boolean on) { prefs.edit().putBoolean("enabled", on).apply(); }

    public long pausedUntil() { return prefs.getLong("pausedUntil", 0); }
    public void setPausedUntil(long t) { prefs.edit().putLong("pausedUntil", t).apply(); }
    public boolean isPaused() { return pausedUntil() > System.currentTimeMillis(); }

    /** Style for anyone not on the list, or null for no light. */
    public Style everyoneElse() { return Style.from(prefs.getString("everyone", null)); }
    public void setEveryoneElse(Style p) { prefs.edit().putString("everyone", p == null ? null : p.name()).apply(); }

    // Quiet hours: a daily window with no lights (minutes after midnight).
    public boolean quietOn() { return prefs.getBoolean("quietOn", false); }
    public void setQuietOn(boolean on) { prefs.edit().putBoolean("quietOn", on).apply(); }
    public int quietStart() { return prefs.getInt("quietStart", 23 * 60); }
    public int quietEnd() { return prefs.getInt("quietEnd", 7 * 60); }
    public void setQuiet(int start, int end) { prefs.edit().putInt("quietStart", start).putInt("quietEnd", end).apply(); }

    /** Inside the quiet-hours window right now? */
    public boolean inQuietHours() {
        if (!quietOn()) return false;
        java.util.Calendar c = java.util.Calendar.getInstance();
        int now = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
        int s = quietStart(), e = quietEnd();
        if (s == e) return false;
        return s < e ? (now >= s && now < e) : (now >= s || now < e);
    }

    public static String formatMinutes(android.content.Context c, int m) {
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.set(java.util.Calendar.HOUR_OF_DAY, m / 60);
        cal.set(java.util.Calendar.MINUTE, m % 60);
        return android.text.format.DateFormat.getTimeFormat(c).format(cal.getTime());
    }

    public boolean respectDnd() { return prefs.getBoolean("respectDnd", true); }
    public void setRespectDnd(boolean on) { prefs.edit().putBoolean("respectDnd", on).apply(); }

    /** Lights should react right now. */
    public boolean active() { return enabled() && !isPaused(); }
}
