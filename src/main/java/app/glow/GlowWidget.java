package app.glow;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.text.format.DateFormat;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Date;
import java.util.List;

/** Home screen widget: on/off, pause for an hour, and quick previews of your first three people. */
public final class GlowWidget extends AppWidgetProvider {
    private static final int[] SLOT_IDS = {R.id.w_p1, R.id.w_p2, R.id.w_p3};

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) m.updateAppWidget(id, build(c));
    }

    public static void refreshAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, GlowWidget.class));
        if (ids.length == 0) return;
        RemoteViews v = build(c);
        for (int id : ids) m.updateAppWidget(id, v);
    }

    private static RemoteViews build(Context c) {
        Store s = GlowApp.get().store();
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_glow);
        List<Person> people = s.list(false);

        String status;
        boolean lit;
        if (!s.enabled()) { status = "Off"; lit = false; }
        else if (s.isPaused()) {
            status = "Paused until " + DateFormat.getTimeFormat(c).format(new Date(s.pausedUntil()));
            lit = false;
        } else if (s.inQuietHours()) {
            status = "Quiet until " + Store.formatMinutes(c, s.quietEnd());
            lit = false;
        } else {
            status = people.size() == 1 ? "On · 1 person" : "On · " + people.size() + " people";
            lit = true;
        }
        v.setTextViewText(R.id.w_status, status);
        v.setImageViewResource(R.id.w_dot, lit ? R.drawable.dot_on : R.drawable.dot_off);
        v.setTextViewText(R.id.w_power, s.enabled() ? "Turn off" : "Turn on");
        v.setTextViewText(R.id.w_pause, s.isPaused() ? "Resume" : "Pause 1h");
        v.setViewVisibility(R.id.w_pause, s.enabled() ? View.VISIBLE : View.GONE);

        v.setOnClickPendingIntent(R.id.w_power, action(c, WidgetActions.TOGGLE, null, 1));
        v.setOnClickPendingIntent(R.id.w_pause, action(c, s.isPaused() ? WidgetActions.RESUME : WidgetActions.PAUSE, null, 2));
        v.setOnClickPendingIntent(R.id.w_title, PendingIntent.getActivity(c, 3,
                new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));

        for (int i = 0; i < SLOT_IDS.length; i++) {
            if (i < people.size()) {
                Person p = people.get(i);
                v.setViewVisibility(SLOT_IDS[i], View.VISIBLE);
                v.setTextViewText(SLOT_IDS[i], p.initials());
                v.setOnClickPendingIntent(SLOT_IDS[i], action(c, WidgetActions.PREVIEW, p.id, 10 + i));
            } else {
                v.setViewVisibility(SLOT_IDS[i], View.GONE);
            }
        }
        return v;
    }

    private static PendingIntent action(Context c, String action, String personId, int req) {
        Intent i = new Intent(c, WidgetActions.class).setAction(action);
        if (personId != null) i.putExtra("id", personId);
        return PendingIntent.getBroadcast(c, req, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
