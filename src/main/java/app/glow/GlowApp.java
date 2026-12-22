package app.glow;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;

public final class GlowApp extends Application {
    public static final String STATUS_CHANNEL = "glow_status";
    private static GlowApp instance;
    private GlyphEngine engine;
    private Store store;

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        store = new Store(this);
        engine = new GlyphEngine(this);
        NotificationChannel ch = new NotificationChannel(STATUS_CHANNEL, "Glyph Flare running",
                NotificationManager.IMPORTANCE_MIN);
        ch.setDescription("A quiet notice that keeps Glyph Flare ready to light up.");
        ch.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
    }

    public static GlowApp get() { return instance; }
    public GlyphEngine engine() { return engine; }
    public Store store() { return store; }
}
