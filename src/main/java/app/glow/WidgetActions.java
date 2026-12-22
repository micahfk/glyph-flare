package app.glow;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class WidgetActions extends BroadcastReceiver {
    static final String TOGGLE = "app.glow.TOGGLE";
    static final String PAUSE = "app.glow.PAUSE";
    static final String RESUME = "app.glow.RESUME";
    static final String PREVIEW = "app.glow.PREVIEW";
    static final String REFRESH = "app.glow.REFRESH";

    @Override public void onReceive(Context c, Intent i) {
        Store s = GlowApp.get().store();
        String a = i.getAction();
        if (TOGGLE.equals(a)) {
            boolean on = !s.enabled();
            s.setEnabled(on);
            s.setPausedUntil(0);
            if (on) GlowService.start(c); else { GlowApp.get().engine().stop(); GlowService.stop(c); }
        } else if (PAUSE.equals(a)) {
            long until = System.currentTimeMillis() + 60 * 60 * 1000;
            s.setPausedUntil(until);
            GlowApp.get().engine().stop();
            AlarmManager am = c.getSystemService(AlarmManager.class);
            PendingIntent refresh = PendingIntent.getBroadcast(c, 99,
                    new Intent(c, WidgetActions.class).setAction(REFRESH), PendingIntent.FLAG_IMMUTABLE);
            am.set(AlarmManager.RTC, until + 1000, refresh);
        } else if (RESUME.equals(a)) {
            s.setPausedUntil(0);
        } else if (PREVIEW.equals(a)) {
            Person p = s.find(i.getStringExtra("id"));
            if (p != null) GlowApp.get().engine().play(p.show());
        }
        GlowWidget.refreshAll(c);
    }
}
