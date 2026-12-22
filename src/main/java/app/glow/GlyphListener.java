package app.glow;

import android.app.Notification;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;
import java.util.Map;

/** Watches every notification and lights the Glyphs for the people on your list. */
public final class GlyphListener extends NotificationListenerService {
    private static final long DEDUPE_MS = 4000;
    private static final long REPEAT_EVERY_MS = 15000;
    private static final long REPEAT_FOR_MS = 10 * 60 * 1000;

    private final Map<String, Long> lastFired = new HashMap<>();
    /** "Until seen" repeats, one per person (not per notification, since apps often re-post under new keys). */
    private final Map<String, Repeat> repeating = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final class Repeat implements Runnable {
        final String personId, personName;
        final boolean breakQuiet;
        final Playable show;
        final long started = System.currentTimeMillis();
        int count;
        PowerManager.WakeLock wake;

        Repeat(Person p) {
            personId = p.id;
            personName = p.label();
            breakQuiet = p.breakQuiet;
            show = p.show();
            // Keep the CPU awake between repeats; otherwise a sleeping phone silently skips them.
            wake = getSystemService(PowerManager.class)
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "glow:until-seen");
            wake.setReferenceCounted(false);
            wake.acquire(REPEAT_FOR_MS + 5000);
        }

        @Override public void run() {
            if (!GlowApp.get().store().active()) { end("Glyph Flare was turned off or paused"); return; }
            if (System.currentTimeMillis() - started > REPEAT_FOR_MS) { end("10 minutes passed"); return; }
            if (!stillWaiting(personId)) { end("you checked it"); return; }
            count++;
            if (GlowApp.get().store().inQuietHours() && !breakQuiet) {
                // Quiet hours started: keep waiting, but stay dark.
                handler.postDelayed(this, REPEAT_EVERY_MS);
                return;
            }
            GlowApp.get().engine().play(show);
            if (count == 1 || count % 4 == 0) GlowLog.log(GlyphListener.this, "Still glowing for " + personName + " (repeat " + count + ")");
            handler.postDelayed(this, REPEAT_EVERY_MS);
        }

        void cancel() {
            handler.removeCallbacks(this);
            if (wake.isHeld()) wake.release();
        }

        void end(String why) {
            cancel();
            repeating.remove(personId);
            GlowLog.log(GlyphListener.this, "Stopped glowing for " + personName + ": " + why);
        }
    }

    @Override public void onListenerConnected() {
        GlowService.start(this);
        GlowApp.get().engine().connect();
        GlowLog.log(this, "Listening for notifications");
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn, RankingMap rankingMap) {
        Store store = GlowApp.get().store();
        if (!store.active()) return;
        String pkg = sbn.getPackageName();
        if (!accept(sbn)) return;

        Notification n = sbn.getNotification();
        String key = sbn.getKey();
        Long last = lastFired.get(key);
        long now = System.currentTimeMillis();
        if (last != null) {
            if (now - last < DEDUPE_MS) return;
            if ((n.flags & Notification.FLAG_ONLY_ALERT_ONCE) != 0) return;
        }

        if (store.respectDnd() && rankingMap != null) {
            Ranking r = new Ranking();
            if (rankingMap.getRanking(key, r) && !r.matchesInterruptionFilter()) return;
        }

        Matcher.Who who = Matcher.extract(n);
        who.pkg = pkg;
        Person p = Matcher.match(who, store.people());
        boolean quiet = store.inQuietHours();
        Playable show;
        if (p != null) {
            if (quiet && !p.breakQuiet) {
                GlowLog.log(this, p.label() + " on " + appName(pkg) + ", kept dark (quiet hours)");
                return;
            }
            show = p.show();
        } else {
            if (quiet) return;
            Style fallback = store.everyoneElse();
            if (fallback == null || !who.looksPersonal) return;
            show = Show.uniform(fallback, 1);
        }

        lastFired.put(key, now);
        if (lastFired.size() > 200) lastFired.clear();
        GlowService.start(this);
        GlowApp.get().engine().play(show);
        String app = appName(pkg);
        if (p == null) {
            GlowLog.log(this, "Someone else on " + app);
            return;
        }
        String who2 = p.label();
        GlowLog.log(this, who2 + " on " + app + (p.untilSeen ? " (glowing until you check)" : ""));
        if (p.untilSeen) {
            Repeat old = repeating.remove(p.id);
            if (old != null) old.cancel();
            Repeat r = new Repeat(p);
            repeating.put(p.id, r);
            handler.postDelayed(r, REPEAT_EVERY_MS);
        }
    }

    private boolean accept(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (getPackageName().equals(pkg)) return false;
        if ("android".equals(pkg) || "com.android.systemui".equals(pkg)) return false;
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        boolean isCall = Notification.CATEGORY_CALL.equals(n.category);
        return !sbn.isOngoing() || isCall;
    }

    /** Is any notification from this person still in the shade? */
    private boolean stillWaiting(String personId) {
        Person p = GlowApp.get().store().find(personId);
        if (p == null) return false;
        StatusBarNotification[] active;
        try { active = getActiveNotifications(); } catch (Throwable t) { return true; }
        if (active == null) return true;
        java.util.List<Person> just = java.util.Collections.singletonList(p);
        for (StatusBarNotification sbn : active) {
            if (!accept(sbn)) continue;
            Matcher.Who who = Matcher.extract(sbn.getNotification());
            who.pkg = sbn.getPackageName();
            if (Matcher.match(who, just) != null) return true;
        }
        return false;
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (repeating.isEmpty()) return;
        // Apps often remove and re-post a notification when it updates. Wait a moment, then check
        // whether anything from that person is still showing before deciding you've seen it.
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                for (Repeat r : new java.util.ArrayList<>(repeating.values())) {
                    if (!stillWaiting(r.personId)) {
                        r.end("you checked it");
                        GlowApp.get().engine().stop();
                    }
                }
            }
        }, 1500);
    }

    @Override public void onListenerDisconnected() {
        for (Repeat r : repeating.values()) r.cancel();
        repeating.clear();
        GlowLog.log(this, "Stopped listening (Android disconnected Glyph Flare)");
    }

    private String appName(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }
}
