package app.glow;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateFormat;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * A short, on-device log of what Glyph Flare did, shown on the main screen so problems can be traced.
 * Kept only in the app's private storage, never in the system log, since it holds names.
 */
public final class GlowLog {
    private static final int MAX = 40;
    private GlowLog() {}

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("glow_log", Context.MODE_PRIVATE);
    }

    public static synchronized void log(Context c, String msg) {
        SharedPreferences p = prefs(c);
        String time = DateFormat.getTimeFormat(c).format(new Date());
        String line = time + "  " + msg;
        String all = p.getString("lines", "");
        List<String> lines = new ArrayList<>();
        lines.add(line);
        for (String l : all.split("\n")) if (!l.isEmpty() && lines.size() < MAX) lines.add(l);
        p.edit().putString("lines", android.text.TextUtils.join("\n", lines)).apply();
    }

    /** Newest first. */
    public static synchronized String recent(Context c, int n) {
        String[] all = prefs(c).getString("lines", "").split("\n");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(n, all.length); i++) {
            if (all[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append('\n');
            sb.append(all[i]);
        }
        return sb.toString();
    }

    public static synchronized void clear(Context c) {
        prefs(c).edit().clear().apply();
    }
}
