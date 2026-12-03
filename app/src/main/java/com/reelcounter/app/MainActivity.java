package com.reelcounter.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    static final int CREAM = 0xFFF2F0EA;
    static final int BG = 0xFF18181E;
    static final int RED = 0xFFFF0000;
    static final int MUTED = 0x99F2F0EA;

    private float dens, s;
    private CircleView circle;
    private ChartView chart;
    private PeakView peak;
    private TextView tag, line, setup;
    private FrameLayout page, c1;
    private int shownCount = 0;

    private float u() { return s * dens; }

    static int ca(int color, float k) {
        return (((int) (Color.alpha(color) * k)) << 24) | (color & 0xFFFFFF);
    }

    private int px(float m) { return Math.round(m * s * dens); }

    private Typeface wt(int w) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(Typeface.DEFAULT, w, false);
        return w >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }

    private TextView tv(String t, float size, int color, int weight) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * u());
        v.setTextColor(color);
        v.setTypeface(wt(weight));
        v.setIncludeFontPadding(false);
        return v;
    }

    private void put(FrameLayout p, View v, float l, float t, float w, float h) {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                w < 0 ? -2 : px(w), h < 0 ? -2 : px(h));
        lp.leftMargin = px(l);
        lp.topMargin = px(t);
        p.addView(v, lp);
    }

    private GradientDrawable glass(float r) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x29F2F0EA, 0x0DF2F0EA});
        g.setCornerRadius(px(r));
        return g;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        dens = dm.density;
        float dpW = dm.widthPixels / dens, dpH = dm.heightPixels / dens;
        s = Math.min(dpW / 236f, (dpH - 80f) / 520f);

        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);

        page = new FrameLayout(this);
        root.addView(page, new FrameLayout.LayoutParams(px(236), px(520),
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));

        circle = new CircleView(this);
        put(page, circle, 8, 24, 220, 220);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER);
        TextView icon = tv("rc.", 13, CREAM, 700);
        icon.setGravity(Gravity.CENTER);
        icon.setLetterSpacing(-0.06f);
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(0xFF111114);
        ib.setCornerRadius(px(8));
        icon.setBackground(ib);
        hdr.addView(icon, new LinearLayout.LayoutParams(px(26), px(26)));
        TextView name = tv("Reel Count", 15, CREAM, 600);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.leftMargin = px(8);
        hdr.addView(name, nlp);
        put(page, hdr, 0, 14, 236, 26);

        c1 = new FrameLayout(this);
        c1.setBackground(glass(22));
        put(page, c1, 20, 222, 196, 82);
        tag = tv("", 11, MUTED, 600);
        tag.setLetterSpacing(0.12f);
        tag.setGravity(Gravity.CENTER);
        put(c1, tag, 0, 12, 196, -1);
        line = tv("", 15, CREAM, 500);
        line.setGravity(Gravity.CENTER);
        line.setMaxLines(2);
        line.setLineSpacing(0f, 1.2f);
        line.setShadowLayer(14 * u(), 0, 0, 0x33F2F0EA);
        put(c1, line, 12, 30, 172, -1);

        chart = new ChartView(this);
        put(page, chart, 20, 316, 196, 108);
        peak = new PeakView(this);
        put(page, peak, 20, 436, 196, 68);

        setup = new TextView(this);
        setup.setText("Turn on Reel Count");
        setup.setTextColor(BG);
        setup.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14 * u());
        setup.setTypeface(wt(600));
        setup.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setColor(CREAM);
        sb.setCornerRadius(px(22));
        setup.setBackground(sb);
        setup.setPadding(px(22), px(12), px(22), px(12));
        setup.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            }
        });
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-2, -2,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        slp.bottomMargin = px(14);
        root.addView(setup, slp);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String en = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean on = en != null && en.contains(getPackageName() + "/");
        setup.setVisibility(on ? View.GONE : View.VISIBLE);

        String[] ln = Lines.today();
        tag.setText(ln[0]);
        line.setText(ln[1]);
        chart.reload();
        peak.reload();

        DecelerateInterpolator dec = new DecelerateInterpolator(1.6f);
        page.setAlpha(0f);
        page.animate().alpha(1f).setDuration(300).setInterpolator(dec).start();
        circle.setScaleX(0.92f);
        circle.setScaleY(0.92f);
        circle.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(dec).start();
        View[] cards = new View[]{c1, chart, peak};
        for (int i = 0; i < cards.length; i++) {
            cards[i].setAlpha(0f);
            cards[i].setTranslationY(px(14));
            cards[i].animate().alpha(1f).translationY(0f).setStartDelay(80 + i * 70)
                    .setDuration(340).setInterpolator(dec).start();
        }
        chart.animateIn();
        peak.animateIn();

        int t = Store.get(this, 0);
        ValueAnimator a = ValueAnimator.ofInt(shownCount, t);
        a.setDuration(900);
        a.setInterpolator(new DecelerateInterpolator(1.5f));
        a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            public void onAnimationUpdate(ValueAnimator va) {
                circle.setShown((Integer) va.getAnimatedValue());
            }
        });
        a.start();
        shownCount = t;
    }

    class CircleView extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int shown = 0;
        CircleView(Context c) { super(c); }
        void setShown(int v) { shown = v; invalidate(); }
        @Override
        protected void onDraw(Canvas c) {
            float m = u();
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = 78 * m;
            p.setShader(new RadialGradient(cx, cy, 110 * m,
                    new int[]{0x1FF2F0EA, 0x1FF2F0EA, 0x00F2F0EA},
                    new float[]{0f, 78f / 110f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, 110 * m, p);
            p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                    0x3DF2F0EA, 0x12F2F0EA, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);

            String sNum = String.valueOf(shown);
            p.setTypeface(wt(600));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(CREAM);
            float size = sNum.length() >= 4 ? 44 : (sNum.length() == 3 ? 54 : 64);
            p.setTextSize(size * m);
            p.setShadowLayer(14 * m, 0, 0, 0x33F2F0EA);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(sNum, cx, cy - 8 * m - (fm.ascent + fm.descent) / 2f, p);
            p.clearShadowLayer();

            p.setTypeface(wt(500));
            p.setTextSize(13 * m);
            p.setColor(MUTED);
            c.drawText("reels today", cx, cy + 40 * m, p);
        }
    }

    class ChartView extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] v = new int[7];
        float prog = 1f;
        ChartView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }
        void animateIn() {
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(800);
            a.setStartDelay(150);
            a.setInterpolator(new DecelerateInterpolator(1.4f));
            a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator va) {
                    prog = (Float) va.getAnimatedValue();
                    invalidate();
                }
            });
            prog = 0f;
            a.start();
        }
        void reload() {
            for (int i = 0; i < 7; i++) v[i] = Store.get(getContext(), 6 - i);
            invalidate();
        }
        @Override
        protected void onDraw(Canvas c) {
            float m = u(), w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, w, h, 0x29F2F0EA, 0x0DF2F0EA, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, w, h), 22 * m, 22 * m, p);
            p.setShader(null);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(wt(500));
            p.setTextSize(13 * m);
            p.setColor(MUTED);
            c.drawText("Last 7 days", 16 * m, 23 * m, p);
            int max = 1;
            for (int x : v) max = Math.max(max, x);
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 7; i++) {
                float cx = (28 + 23.33f * i) * m;
                float k = Math.max(0f, Math.min(1f, prog * 1.6f - i * 0.1f));
                float bh = Math.max(3 * m, 34 * m * v[i] / max) * k;
                boolean t = i == 6;
                RectF r = new RectF(cx - 5 * m, 80 * m - bh, cx + 5 * m, 80 * m);
                if (t) {
                    p.setColor(ca(0x40F2F0EA, k));
                    p.setMaskFilter(new BlurMaskFilter(10 * m, BlurMaskFilter.Blur.NORMAL));
                    c.drawRoundRect(r, 3.5f * m, 3.5f * m, p);
                    p.setMaskFilter(null);
                }
                p.setColor(ca(t ? CREAM : 0x57F2F0EA, k));
                c.drawRoundRect(r, 3.5f * m, 3.5f * m, p);
                p.setTextSize(12 * m);
                p.setTypeface(wt(t ? 600 : 500));
                p.setColor(ca(t ? CREAM : 0xCCF2F0EA, k));
                c.drawText(String.valueOf(v[i]), cx, 80 * m - bh - 4 * m, p);
                p.setColor(t ? CREAM : MUTED);
                c.drawText(Store.letter(6 - i), cx, 96 * m, p);
            }
        }
    }

    class PeakView extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] blocks = new int[12];
        int peakH = -1, maxB = 0;
        float prog = 1f;
        PeakView(Context c) {
            super(c);
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }
        void animateIn() {
            ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            a.setDuration(800);
            a.setStartDelay(220);
            a.setInterpolator(new DecelerateInterpolator(1.4f));
            a.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                public void onAnimationUpdate(ValueAnimator va) {
                    prog = (Float) va.getAnimatedValue();
                    invalidate();
                }
            });
            prog = 0f;
            a.start();
        }
        void reload() {
            int[] hh = new int[24];
            int best = -1, bv = 0;
            for (int h = 0; h < 24; h++) {
                hh[h] = Store.hour(getContext(), h);
                if (hh[h] > bv) { bv = hh[h]; best = h; }
            }
            peakH = best;
            maxB = 0;
            for (int b = 0; b < 12; b++) {
                blocks[b] = hh[(6 + 2 * b) % 24] + hh[(7 + 2 * b) % 24];
                maxB = Math.max(maxB, blocks[b]);
            }
            invalidate();
        }
        String fmt(int h) {
            int h12 = h % 12 == 0 ? 12 : h % 12;
            return h12 + (h < 12 ? " AM" : " PM");
        }
        @Override
        protected void onDraw(Canvas c) {
            float m = u(), w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, w, h, 0x29F2F0EA, 0x0DF2F0EA, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, w, h), 22 * m, 22 * m, p);
            p.setShader(null);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(wt(500));
            p.setTextSize(13 * m);
            p.setColor(MUTED);
            c.drawText("Peak hours", 16 * m, 23 * m, p);

            p.setTypeface(wt(600));
            p.setTextSize(24 * m);
            if (peakH >= 0) {
                p.setColor(RED);
                p.setShadowLayer(12 * m, 0, 0, 0x4DFF0000);
            } else {
                p.setColor(MUTED);
            }
            c.drawText(peakH >= 0 ? fmt(peakH) : "--", 16 * m, 52 * m, p);
            p.clearShadowLayer();

            int pb = peakH < 0 ? -1 : ((peakH - 6 + 24) % 24) / 2;
            float x0 = w - 16 * m - 88 * m;
            for (int b = 0; b < 12; b++) {
                float k = Math.max(0f, Math.min(1f, prog * 1.6f - b * 0.05f));
                float bh = ((maxB == 0) ? 3 * m : Math.max(3 * m, 36 * m * blocks[b] / maxB)) * k;
                RectF r = new RectF(x0 + 7.5f * m * b, 56 * m - bh, x0 + 7.5f * m * b + 5 * m, 56 * m);
                if (b == pb) {
                    p.setColor(0x59FF0000);
                    p.setMaskFilter(new BlurMaskFilter(10 * m, BlurMaskFilter.Blur.NORMAL));
                    c.drawRoundRect(r, 2 * m, 2 * m, p);
                    p.setMaskFilter(null);
                    p.setColor(RED);
                } else {
                    p.setColor(0x57F2F0EA);
                }
                c.drawRoundRect(r, 2 * m, 2 * m, p);
            }
        }
    }
}
