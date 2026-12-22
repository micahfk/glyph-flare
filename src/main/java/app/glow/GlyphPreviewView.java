package app.glow;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** A drawing of the back of the Phone (2) that shows patterns and lets you tap zones on and off. */
public final class GlyphPreviewView extends View {
    public interface OnZoneTapped { void onZoneTapped(int zone); }

    private static final float W = GlyphGeometry.W, H = GlyphGeometry.H;

    private final Path[] paths = new Path[Glyphs.CHANNELS];
    private final Path[] drawn = new Path[Glyphs.CHANNELS];
    private final float[] level = new float[Glyphs.CHANNELS];
    private final Paint glyph = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean playing;
    private int zones = Glyphs.ALL_ZONES;
    private boolean showZones = true;
    private int focused;
    private boolean interactive;
    private OnZoneTapped tapListener;
    private float scale, ox, oy;
    private int token;

    public GlyphPreviewView(Context c) { this(c, null); }

    public GlyphPreviewView(Context c, AttributeSet a) {
        super(c, a);
        glyph.setStyle(Paint.Style.STROKE);
        glyph.setStrokeCap(Paint.Cap.ROUND);
        body.setColor(0xFF121212);
        edge.setStyle(Paint.Style.STROKE);
        edge.setColor(0xFF2C2C2C);
        buildPaths();
    }

    public void setInteractive(boolean on, OnZoneTapped l) { interactive = on; tapListener = l; }

    /** Zones that have a style (drawn dim grey while idle). */
    public void setZones(int z) { zones = z; invalidate(); }

    /** Zones being edited, as a mask (drawn in red while idle), or 0. */
    public void setFocused(int zone) { focused = zone; invalidate(); }

    private void buildPaths() {
        GlyphGeometry.Shape[] shapes = GlyphGeometry.shapes();
        float[] c = GlyphGeometry.CAMERA;
        float r = c[4];
        for (int ch = 0; ch < shapes.length; ch++) {
            GlyphGeometry.Shape sh = shapes[ch];
            Path p = new Path();
            float[] v = sh.v;
            switch (sh.kind) {
                case GlyphGeometry.ARC:
                    p.addArc(new RectF(v[0] - v[2], v[1] - v[2], v[0] + v[2], v[1] + v[2]), v[3], v[4]);
                    break;
                case GlyphGeometry.LINE:
                    p.moveTo(v[0], v[1]);
                    p.lineTo(v[2], v[3]);
                    break;
                case GlyphGeometry.DOT:
                    p.moveTo(v[0], v[1]);
                    p.lineTo(v[0], v[1] + 0.001f);
                    break;
                case GlyphGeometry.PILL_TOP: {
                    float mid = (c[1] + c[3]) / 2f - 0.012f;
                    p.moveTo(c[0], mid);
                    p.lineTo(c[0], c[1] + r);
                    p.arcTo(new RectF(c[0], c[1], c[2], c[1] + 2 * r), 180, 180);
                    p.lineTo(c[2], mid);
                    break;
                }
                case GlyphGeometry.PILL_BOTTOM: {
                    float mid = (c[1] + c[3]) / 2f + 0.012f;
                    p.moveTo(c[2], mid);
                    p.lineTo(c[2], c[3] - r);
                    p.arcTo(new RectF(c[0], c[3] - 2 * r, c[2], c[3]), 0, 180);
                    p.lineTo(c[0], mid);
                    break;
                }
            }
            paths[ch] = p;
        }
    }

    private static Path arc(RectF r, float start, float sweep) {
        Path p = new Path();
        p.addArc(r, start, sweep);
        return p;
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float pad = Math.min(w, h) * 0.04f;
        scale = Math.min((w - 2 * pad) / W, (h - 2 * pad) / H);
        ox = (w - W * scale) / 2f;
        oy = (h - H * scale) / 2f;
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(scale, scale);
        m.postTranslate(ox, oy);
        for (int i = 0; i < paths.length; i++) {
            drawn[i] = new Path();
            paths[i].transform(m, drawn[i]);
        }
    }

    private RectF px(float l, float t, float r, float b) {
        return new RectF(ox + l * scale, oy + t * scale, ox + r * scale, oy + b * scale);
    }

    @Override protected void onDraw(Canvas c) {
        if (drawn[0] == null) return;
        float k = scale;
        RectF phone = px(0, 0, W, H);
        c.drawRoundRect(phone, 0.13f * k, 0.13f * k, body);
        edge.setStrokeWidth(2f);
        c.drawRoundRect(phone, 0.13f * k, 0.13f * k, edge);

        Paint cam = new Paint(Paint.ANTI_ALIAS_FLAG);
        cam.setColor(0xFF0A0A0A);
        float[] cm = GlyphGeometry.CAMERA;
        c.drawRoundRect(px(cm[0], cm[1], cm[2], cm[3]), cm[4] * k, cm[4] * k, cam);
        cam.setColor(interactive && (focused & Glyphs.ZONE_CAMERA) != 0 && !playing ? 0xFF3A1416 : 0xFF1C1C1C);
        for (float[] l : GlyphGeometry.LENSES) c.drawCircle(ox + l[0] * k, oy + l[1] * k, l[2] * k, cam);
        Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
        disc.setColor(0xFF181818);
        if (interactive) {
            disc.setColor((focused & Glyphs.ZONE_RING) != 0 && !playing ? 0xFF2A1214 : 0xFF1A1A1A);
            c.drawCircle(ox + 0.5f * k, oy + GlyphGeometry.RING_CY * k, 0.16f * k, disc);
            Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
            label.setColor((focused & Glyphs.ZONE_RING) != 0 && !playing ? 0xFFD71921 : 0xFF6A6A6A);
            label.setTextSize(0.05f * k);
            label.setTextAlign(Paint.Align.CENTER);
            label.setTypeface(android.graphics.Typeface.MONOSPACE);
            c.drawText("WHOLE", ox + 0.5f * k, oy + (GlyphGeometry.RING_CY - 0.008f) * k, label);
            c.drawText("RING", ox + 0.5f * k, oy + (GlyphGeometry.RING_CY + 0.052f) * k, label);
        } else {
            c.drawCircle(ox + 0.5f * k, oy + GlyphGeometry.RING_CY * k, 0.12f * k, disc);
        }

        for (int ch = 0; ch < Glyphs.CHANNELS; ch++) {
            float lv = level[ch];
            int base;
            if (playing) base = 0xFF242424;
            else if (focused != 0 && Glyphs.maskContains(focused, ch)) base = 0xFFD71921;
            else if (showZones && Glyphs.maskContains(zones, ch)) base = 0xFF8C8C8C;
            else base = 0xFF2A2A2A;
            if (lv > 0.01f) {
                int g = 0x24 + Math.round((255 - 0x24) * lv);
                glyph.setColor(Color.rgb(g, g, g));
                glyph.setShadowLayer(0.045f * k * lv + 0.001f, 0, 0, Color.argb(Math.round(220 * lv), 255, 255, 255));
            } else {
                glyph.clearShadowLayer();
                glyph.setColor(base);
            }
            glyph.setStrokeWidth((ch == Glyphs.E1 ? 0.05f : 0.032f) * k);
            c.drawPath(drawn[ch], glyph);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!interactive) return super.onTouchEvent(e);
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() != MotionEvent.ACTION_UP) return true;
        float x = (e.getX() - ox) / scale, y = (e.getY() - oy) / scale;
        int zone = hit(x, y);
        if (zone != 0) {
            performClick();
            if (tapListener != null) tapListener.onZoneTapped(zone);
        }
        return true;
    }

    @Override public boolean performClick() { return super.performClick(); }

    private static int hit(float x, float y) { return GlyphGeometry.hit(x, y); }

    /** Animate a show on the drawing. */
    public void play(final Playable show) {
        stop();
        playing = true;
        final int t0 = ++token;
        final long start = android.os.SystemClock.uptimeMillis();
        final int duration = show.durationMs();
        handler.post(new Runnable() {
            @Override public void run() {
                if (t0 != token) return;
                long t = android.os.SystemClock.uptimeMillis() - start;
                if (t >= duration) { stop(); return; }
                show.frame(t, level);
                invalidate();
                handler.postDelayed(this, 16);
            }
        });
    }

    public void stop() {
        token++;
        handler.removeCallbacksAndMessages(null);
        playing = false;
        java.util.Arrays.fill(level, 0f);
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }
}
