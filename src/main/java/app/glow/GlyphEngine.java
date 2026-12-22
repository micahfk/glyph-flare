package app.glow;

import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.nothing.ketchum.Common;
import com.nothing.ketchum.Glyph;
import com.nothing.ketchum.GlyphManager;

import java.util.ArrayList;
import java.util.List;

/** Talks to Nothing's Glyph service and plays {@link Show}s on the real lights. */
public final class GlyphEngine {
    private static final String TAG = "GlowEngine";

    public enum State { IDLE, CONNECTING, READY, FAILED, UNSUPPORTED }

    public interface Listener { void onStateChanged(State s); }

    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    /** Separate from main so play() clearing its frames never cancels the connection watchdog. */
    private final Handler watchdog = new Handler(Looper.getMainLooper());
    private static final long CONNECT_TIMEOUT_MS = 8000;
    /** Re-open the session before a play if it has been idle this long (the service can drop it). */
    private static final long SESSION_REFRESH_MS = 15000;
    private long sessionOpenedAt;
    private String target;
    private String lastFrameError;
    private final List<Listener> listeners = new ArrayList<>();
    private GlyphManager gm;
    private State state = State.IDLE;
    private String error = "";
    private Playable pending;
    private int playToken = 0;
    private android.os.PowerManager.WakeLock wake;
    private long lastPlay;

    GlyphEngine(Context ctx) { this.ctx = ctx.getApplicationContext(); }

    public State state() { return state; }
    public String error() { return error; }

    public void addListener(Listener l) { listeners.add(l); }
    public void removeListener(Listener l) { listeners.remove(l); }

    private void log(String msg) { GlowLog.log(ctx, "Lights: " + msg); }

    private void setState(State s, String err) {
        state = s;
        error = err == null ? "" : err;
        for (Listener l : new ArrayList<>(listeners)) l.onStateChanged(s);
    }

    private static String device() {
        if (Common.is22111()) return Glyph.DEVICE_22111;
        if (Common.is20111()) return Glyph.DEVICE_20111;
        if (Common.is23111()) return Glyph.DEVICE_23111;
        if (Common.is23113()) return Glyph.DEVICE_23113;
        if (Common.is24111()) return Glyph.DEVICE_24111;
        return null;
    }

    public static boolean isPhone2() {
        try { return Common.is22111(); } catch (Throwable t) { return false; }
    }

    /** True if Nothing's Glyph service app is installed and visible to us. */
    private boolean serviceInstalled() {
        try {
            ctx.getPackageManager().getPackageInfo("com.nothing.thirdparty", 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Connect to the Glyph service (safe to call repeatedly). */
    public void connect() {
        if (state == State.READY || state == State.CONNECTING) return;
        String dev;
        try { dev = device(); } catch (Throwable t) { dev = null; }
        if (dev == null) {
            setState(State.UNSUPPORTED, "This doesn't look like a Nothing phone with Glyph lights.");
            log("this phone isn't a supported Nothing phone");
            return;
        }
        if (!serviceInstalled()) {
            setState(State.FAILED, "Nothing's Glyph service (com.nothing.thirdparty) wasn't found.");
            log("Nothing's Glyph service wasn't found on this phone");
            return;
        }
        target = dev;
        setState(State.CONNECTING, null);
        final GlyphManager m;
        try {
            m = GlyphManager.getInstance(ctx);
            gm = m;
            m.init(new GlyphManager.Callback() {
                @Override public void onServiceConnected(ComponentName name) {
                    watchdog.removeCallbacksAndMessages(null);
                    if (gm != m) return;   // a newer attempt replaced this one
                    boolean ok;
                    try { ok = m.register(target); } catch (Throwable t) { ok = false; }
                    if (!ok) {
                        setState(State.FAILED, "The Glyph service didn't accept Glyph Flare.");
                        log("connected, but the Glyph service refused Glyph Flare (register=false)");
                        return;
                    }
                    if (!openSession("connected")) return;
                    setState(State.READY, null);
                    if (pending != null) { Playable p = pending; pending = null; play(p); }
                }

                @Override public void onServiceDisconnected(ComponentName name) {
                    log("the Glyph service disconnected; will reconnect on the next light");
                    sessionOpenedAt = 0;
                    setState(State.IDLE, null);
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "init", t);
            setState(State.FAILED, String.valueOf(t.getMessage()));
            log("couldn't start the Glyph connection: " + t);
            return;
        }
        // If the service never answers, don't stay stuck in CONNECTING forever.
        watchdog.removeCallbacksAndMessages(null);
        watchdog.postDelayed(new Runnable() {
            @Override public void run() {
                if (state != State.CONNECTING || gm != m) return;
                log("the Glyph service didn't answer within 8 s; will retry on the next light");
                try { m.unInit(); } catch (Throwable ignored) { }
                gm = null;
                setState(State.IDLE, null);
            }
        }, CONNECT_TIMEOUT_MS);
    }

    /** Opens (or re-opens) the Glyph session. Returns false and records why if it fails. */
    private boolean openSession(String why) {
        try {
            gm.openSession();
            sessionOpenedAt = android.os.SystemClock.elapsedRealtime();
            if (!"refresh".equals(why)) log(why + ", session open");
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "openSession", t);
            setState(State.FAILED, String.valueOf(t.getMessage()));
            log("couldn't open a Glyph session: " + t.getClass().getSimpleName() + " " + t.getMessage());
            return false;
        }
    }

    /**
     * Call when Glyph Flare comes to the screen. Nothing's service ties drawing rights to the app in
     * front, so a session opened earlier in the background may not count; open it again now.
     */
    public void onForeground() {
        if (state == State.READY) {
            try { gm.register(target); } catch (Throwable ignored) { }
            openSession("refresh");
        } else {
            connect();
        }
    }

    public void disconnect() {
        stop();
        watchdog.removeCallbacksAndMessages(null);
        sessionOpenedAt = 0;
        if (gm != null) {
            try { gm.closeSession(); } catch (Throwable ignored) { }
            try { gm.unInit(); } catch (Throwable ignored) { }
        }
        gm = null;
        setState(State.IDLE, null);
    }

    private static final int FRAME_MS = 30;
    private static final int MAX_BRIGHTNESS = 4000;

    /** Play a show now, replacing whatever is showing. Every zone is mixed into one frame per tick. */
    public void play(final Playable show) {
        if (state != State.READY) {
            pending = show;
            if (state == State.FAILED || state == State.UNSUPPORTED) {
                log("can't light up: " + (error.isEmpty() ? state.name().toLowerCase() : error));
                if (state == State.FAILED) { setState(State.IDLE, null); connect(); }
            } else {
                log("not connected yet, connecting first");
                connect();
            }
            return;
        }
        long nowMs = android.os.SystemClock.elapsedRealtime();
        if (nowMs - sessionOpenedAt > SESSION_REFRESH_MS || nowMs - lastPlay > SESSION_REFRESH_MS) {
            // The 1.0 build opened the session once and lights stopped showing; refresh it after a quiet spell.
            try { gm.register(target); } catch (Throwable ignored) { }
            if (!openSession("refresh")) return;
        }
        lastPlay = nowMs;
        lastFrameError = null;
        final int token = ++playToken;
        main.removeCallbacksAndMessages(null);
        // Keep the CPU awake for the length of the show so the frames aren't frozen by deep sleep.
        if (wake == null) {
            wake = ((android.os.PowerManager) ctx.getSystemService(Context.POWER_SERVICE))
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "glow:play");
            wake.setReferenceCounted(false);
        }
        wake.acquire(show.durationMs() + 1000);
        final long start = android.os.SystemClock.uptimeMillis();
        final int duration = show.durationMs();
        final float[] buf = new float[Glyphs.CHANNELS];
        final int[] out = new int[Glyphs.CHANNELS];
        main.post(new Runnable() {
            @Override public void run() {
                if (token != playToken || gm == null) return;
                long t = android.os.SystemClock.uptimeMillis() - start;
                if (t >= duration) {
                    safeOff();
                    if (wake != null && wake.isHeld()) wake.release();
                    return;
                }
                show.frame(t, buf);
                for (int i = 0; i < out.length; i++) out[i] = Math.round(buf[i] * MAX_BRIGHTNESS);
                try {
                    gm.setFrameColors(out);
                } catch (Throwable e) {
                    Log.w(TAG, "frame", e);
                    String msg = e.getClass().getSimpleName() + " " + e.getMessage();
                    if (!msg.equals(lastFrameError)) {
                        lastFrameError = msg;
                        log("the Glyph service rejected a frame: " + msg);
                    }
                }
                main.postDelayed(this, FRAME_MS);
            }
        });
    }

    public void stop() {
        playToken++;
        main.removeCallbacksAndMessages(null);
        pending = null;
        safeOff();
        if (wake != null && wake.isHeld()) wake.release();
    }

    private void safeOff() {
        if (gm == null || state != State.READY) return;
        try { gm.turnOff(); } catch (Throwable ignored) { }
    }
}
