package app.glow;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;
import android.util.Log;

/** Keeps Glyph Flare in the foreground so the Glyph service lets it drive the lights. */
public final class GlowService extends Service {
    private static boolean running;

    public static void start(Context c) {
        if (running) return;
        if (!GlowApp.get().store().enabled()) return;
        try {
            c.startForegroundService(new Intent(c, GlowService.class));
        } catch (Throwable t) {
            Log.w("GlowService", "could not start", t);
        }
    }

    public static void stop(Context c) {
        c.stopService(new Intent(c, GlowService.class));
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        PendingIntent open = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, GlowApp.STATUS_CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Glyph Flare is ready")
                .setContentText("Lights up when your people reach out")
                .setContentIntent(open)
                .setOngoing(true)
                .build();
        try {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            running = true;
        } catch (Throwable t) {
            Log.w("GlowService", "startForeground", t);
            stopSelf();
            return START_NOT_STICKY;
        }
        GlowApp.get().engine().connect();
        return START_STICKY;
    }

    @Override public void onDestroy() {
        running = false;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
