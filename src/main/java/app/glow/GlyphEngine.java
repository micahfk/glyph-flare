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

    /** Connect to the Glyph service (safe to call repeatedly). */
    public void connect() {
        if (state == State.READY || state == State.CONNECTING) return;
        String dev;
        try { dev = device(); } catch (Throwable t) { dev = null; }
        if (dev == null) {
            setState(State.UNSUPPORTED, "This doesn't look like a Nothing phone with Glyph lights.");
            return;
        }
        final String target = dev;
        setState(State.CONNECTING, null);
        try {
            gm = GlyphManager.getInstance(ctx);
            gm.init(new GlyphManager.Callback() {
                @Override public void onServiceConnected(ComponentName name) {
                    boolean ok;
                    try { ok = gm.register(target); } catch (Throwable t) { ok = false; }
                    if (!ok) {
                        setState(State.FAILED, "The Glyph service didn't accept Glow.");
                        return;
                    }
                    try {
                        gm.openSession();
                        setState(State.READY, null);
                        if (pending != null) { Playable p = pending; pending = null; play(p); }
                    } catch (Throwable t) {
                        Log.w(TAG, "openSession", t);
                        setState(State.FAILED, String.valueOf(t.getMessage()));
                    }
                }

                @Override public void onServiceDisconnected(ComponentName name) {
                    setState(State.IDLE, null);
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "init", t);
            setState(State.FAILED, String.valueOf(t.getMessage()));
        }
    }

    public void disconnect() {
        stop();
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
            connect();
            return;
        }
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
