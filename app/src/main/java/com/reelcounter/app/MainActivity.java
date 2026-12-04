package com.reelcounter.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class MainActivity extends Activity {
    static final int CREAM = 0xFFF2F0EA;
    static final int BG = 0xFF18181E;
    static final int RED = 0xFFFF0000;
    static final int MUTED = 0x99F2F0EA;
    static final int TITLE = 0xEBF2F0EA;

    private float dens;
    private LinearLayout page;
    private FrameLayout c1, appsCard;
    private CircleView circle;
    private ChartView chart;
    private PeakView peak;
    private TextView tag, line, appsHint;
    private LinearLayout appsRow;
    private int shownCount = 0;

    private int dp(float v) { return Math.round(v * dens); }

    private Typeface wt(int w) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(Typeface.DEFAULT, w, false);
        return w >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }

    static int ca(int color, float k) {
        return (((int) (Color.alpha(color) * k)) << 24) | (color & 0xFFFFFF);
    }

    private TextView tv(String t, float sizeDp, int color, int weight) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizeDp * dens);
        v.setTextColor(color);
        v.setTypeface(wt(weight));
        v.setIncludeFontPadding(false);
        return v;
    }

    private GradientDrawable glass(float r) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x29F2F0EA, 0x0DF2F0EA});
        g.setCornerRadius(dp(r));
        return g;
    }

    private FrameLayout newCard() {
        FrameLayout c = new FrameLayout(this);
        c.setBackground(glass(24));
        return c;
    }

    private View spacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, 0, weight));
        return v;
    }

    private void addCard(View v, float h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(h));
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        lp.topMargin = dp(6);
        page.addView(v, lp);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dens = getResources().getDisplayMetrics().widthPixels / 411f;
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        sv.setFitsSystemWindows(true);
        sv.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        sv.addView(page, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER);
        TextView icon = tv("rc.", 18, CREAM, 700);
        icon.setGravity(Gravity.CENTER);
        icon.setLetterSpacing(-0.06f);
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(0xFF111114);
        ib.setCornerRadius(dp(11));
        icon.setBackground(ib);
        hdr.addView(icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView name = tv("Reel Count", 22, CREAM, 600);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(-2, -2);
        nlp.leftMargin = dp(12);
        hdr.addView(name, nlp);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, dp(40));
        hlp.topMargin = dp(14);
        page.addView(hdr, hlp);

        page.addView(spacer(0.9f));

        circle = new CircleView(this);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(364), dp(364));
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        clp.topMargin = -dp(24);
        clp.bottomMargin = -dp(24);
        page.addView(circle, clp);

        page.addView(spacer(1.1f));

        c1 = newCard();
        tag = tv("", 14, TITLE, 600);
        tag.setLetterSpacing(0.07f);
        tag.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(15);
        c1.addView(tag, tlp);
        line = tv("", 20, CREAM, 500);
        line.setGravity(Gravity.CENTER);
        line.setSingleLine(true);
        line.setShadowLayer(12 * dens, 0, 0, 0x33F2F0EA);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams(-1, -2);
        llp.topMargin = dp(38);
        llp.leftMargin = dp(16);
        llp.rightMargin = dp(16);
        c1.addView(line, llp);
        addCard(c1, 80);

        page.addView(spacer(1f));
        chart = new ChartView(this);
        addCard(chart, 124);

        page.addView(spacer(1f));
        peak = new PeakView(this);
        addCard(peak, 96);

        page.addView(spacer(1f));
        appsCard = newCard();
        TextView at = tv("Most used today", 14, TITLE, 600);
        FrameLayout.LayoutParams atl = new FrameLayout.LayoutParams(-2, -2);
        atl.topMargin = dp(14);
        atl.leftMargin = dp(20);
        appsCard.addView(at, atl);
        appsRow = new LinearLayout(this);
        appsRow.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams arl = new FrameLayout.LayoutParams(-1, dp(52));
        arl.topMargin = dp(38);
        appsCard.addView(appsRow, arl);
        appsHint = tv("Allow usage access to see your top apps", 12.5f, MUTED, 500);
        appsHint.setVisibility(View.GONE);
        FrameLayout.LayoutParams ahl = new FrameLayout.LayoutParams(-2, -2);
        ahl.topMargin = dp(52);
        ahl.leftMargin = dp(20);
        appsCard.addView(appsHint, ahl);
        addCard(appsCard, 96);

        page.addView(new View(this), new LinearLayout.LayoutParams(-1, dp(18)));

        setContentView(sv);
    }

    private void loadApps() {
        appsRow.removeAllViews();
        appsHint.setVisibility(View.GONE);
        List<String> pk = new ArrayList<>();
        try {
            final UsageStatsManager um = (UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            Calendar c = Calendar.getInstance();
            c.set(Calendar.HOUR_OF_DAY, 0);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            Map<String, UsageStats> m = um.queryAndAggregateUsageStats(c.getTimeInMillis(), System.currentTimeMillis());
            List<UsageStats> list = new ArrayList<>(m.values());
            Collections.sort(list, new Comparator<UsageStats>() {
                public int compare(UsageStats a, UsageStats b) {
                    return Long.compare(b.getTotalTimeInForeground(), a.getTotalTimeInForeground());
                }
            });
            PackageManager pm = getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = pm.resolveActivity(home, 0);
            String launcher = ri != null ? ri.activityInfo.packageName : "";
            for (UsageStats u : list) {
                String p = u.getPackageName();
                if (u.getTotalTimeInForeground() < 30000) continue;
                if (p.equals(getPackageName()) || p.equals(launcher) || p.contains("systemui")) continue;
                if (pm.getLaunchIntentForPackage(p) == null) continue;
                pk.add(p);
                if (pk.size() == 3) break;
            }
        } catch (Exception ignored) {}
        if (pk.isEmpty()) {
            appsHint.setVisibility(View.VISIBLE);
            return;
        }
        PackageManager pm = getPackageManager();
        for (String p : pk) {
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            ImageView iv = new ImageView(this);
            try { iv.setImageDrawable(pm.getApplicationIcon(p)); } catch (Exception ignored) {}
            iv.setClipToOutline(true);
            iv.setOutlineProvider(new ViewOutlineProvider() {
                public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), 9 * dens);
                }
            });
            col.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
            String label = p;
            try { label = pm.getApplicationLabel(pm.getApplicationInfo(p, 0)).toString(); } catch (Exception ignored) {}
            TextView n = tv(label, 11.5f, 0xCCF2F0EA, 500);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            n.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = dp(4);
            col.addView(n, nl);
            appsRow.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        }
    }

    private void fitLine(String text) {
        int avail = getResources().getDisplayMetrics().widthPixels - dp(64);
        Paint p = new Paint(line.getPaint());
        p.setTypeface(wt(500));
        float sz = 20;
        while (sz > 15) {
            p.setTextSize(sz * dens);
            if (p.measureText(text) <= avail) break;
            sz -= 0.5f;
        }
        line.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz * dens);
        line.setText(text);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String[] ln = Lines.today();
        tag.setText(ln[0]);
        fitLine(ln[1]);
        chart.reload();
        peak.reload();
        loadApps();

        DecelerateInterpolator dec = new DecelerateInterpolator(1.6f);
        page.setAlpha(0f);
        page.animate().alpha(1f).setDuration(300).setInterpolator(dec).start();
        circle.setScaleX(0.92f);
        circle.setScaleY(0.92f);
        circle.animate().scaleX(1f).scaleY(1f).setDuration(450).setInterpolator(dec).start();
        View[] cards = new View[]{c1, chart, peak, appsCard};
        for (int i = 0; i < cards.length; i++) {
            cards[i].setAlpha(0f);
            cards[i].setTranslationY(dp(14));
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
            float m = dens;
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = 158 * m;
            p.setShader(new RadialGradient(cx, cy, 182 * m,
                    new int[]{0x1FF2F0EA, 0x1FF2F0EA, 0x00F2F0EA},
                    new float[]{0f, 158f / 182f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, 182 * m, p);
            p.setShader(new LinearGradient(cx - r, cy - r, cx + r, cy + r,
                    0x3DF2F0EA, 0x12F2F0EA, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, r, p);
            p.setShader(null);

            String sNum = String.valueOf(shown);
            p.setTypeface(wt(600));
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(CREAM);
            float size = sNum.length() >= 4 ? 82 : (sNum.length() == 3 ? 108 : 138);
            p.setTextSize(size * m);
            p.setShadowLayer(14 * m, 0, 0, 0x33F2F0EA);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(sNum, cx, cy - 15 * m - (fm.ascent + fm.descent) / 2f, p);
            p.clearShadowLayer();

            p.setTypeface(wt(500));
            p.setTextSize(19.5f * m);
            p.setColor(MUTED);
            c.drawText("reels today", cx, cy + 78 * m, p);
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
            float m = dens, w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, w, h, 0x29F2F0EA, 0x0DF2F0EA, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, w, h), 24 * m, 24 * m, p);
            p.setShader(null);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(wt(600));
            p.setTextSize(14 * m);
            p.setColor(TITLE);
            c.drawText("Last 7 days", 20 * m, 28 * m, p);
            int max = 1;
            for (int x : v) max = Math.max(max, x);
            float slot = (w - 40 * m) / 7f;
            float base = 92 * m;
            p.setTextAlign(Paint.Align.CENTER);
            for (int i = 0; i < 7; i++) {
                float cx = 20 * m + slot * (i + 0.5f);
                float k = Math.max(0f, Math.min(1f, prog * 1.6f - i * 0.1f));
                float bh = Math.max(3 * m, 40 * m * v[i] / max) * k;
                boolean t = i == 6;
                RectF r = new RectF(cx - 12 * m, base - bh, cx + 12 * m, base);
                if (t) {
                    p.setColor(ca(0x40F2F0EA, k));
                    p.setMaskFilter(new BlurMaskFilter(12 * m, BlurMaskFilter.Blur.NORMAL));
                    c.drawRoundRect(r, 4 * m, 4 * m, p);
                    p.setMaskFilter(null);
                }
                p.setColor(ca(t ? CREAM : 0x57F2F0EA, k));
                c.drawRoundRect(r, 4 * m, 4 * m, p);
                p.setTextSize(11.5f * m);
                p.setTypeface(wt(t ? 600 : 500));
                p.setColor(ca(t ? CREAM : 0xCCF2F0EA, k));
                c.drawText(String.valueOf(v[i]), cx, base - bh - 4 * m, p);
                p.setColor(t ? CREAM : MUTED);
                c.drawText(Store.letter(6 - i), cx, 110 * m, p);
            }
        }
    }

    class PeakView extends View {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        int[] blocks = new int[12];
        int peakH = -1, peakDay = 0, maxB = 0;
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
            int bestH = -1, bestD = 0, bv = 0;
            for (int d = 6; d >= 0; d--) {
                for (int h = 0; h < 24; h++) {
                    int v = Store.hourDay(getContext(), d, h);
                    if (v > 0 && v >= bv) { bv = v; bestH = h; bestD = d; }
                }
            }
            peakH = bestH;
            peakDay = bestD;
            int[] hh = new int[24];
            if (bestH >= 0) {
                for (int h = 0; h < 24; h++) hh[h] = Store.hourDay(getContext(), bestD, h);
            }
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
            float m = dens, w = getWidth(), h = getHeight();
            p.setShader(new LinearGradient(0, 0, w, h, 0x29F2F0EA, 0x0DF2F0EA, Shader.TileMode.CLAMP));
            c.drawRoundRect(new RectF(0, 0, w, h), 24 * m, 24 * m, p);
            p.setShader(null);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTypeface(wt(600));
            p.setTextSize(14 * m);
            p.setColor(TITLE);
            c.drawText("Peak hours", 20 * m, 28 * m, p);

            if (peakH >= 0) {
                p.setTextAlign(Paint.Align.RIGHT);
                p.setTypeface(wt(500));
                p.setTextSize(12 * m);
                p.setColor(MUTED);
                c.drawText(Store.dateLabel(peakDay), w - 20 * m, 27.5f * m, p);
                p.setTextAlign(Paint.Align.LEFT);
            }

            p.setTypeface(wt(600));
            p.setTextSize(29 * m);
            if (peakH >= 0) {
                p.setColor(RED);
                p.setShadowLayer(12 * m, 0, 0, 0x4DFF0000);
            } else {
                p.setColor(MUTED);
            }
            c.drawText(peakH >= 0 ? fmt(peakH) : "--", 20 * m, 70 * m, p);
            p.clearShadowLayer();

            int pb = peakH < 0 ? -1 : ((peakH - 6 + 24) % 24) / 2;
            float x0 = w - 20 * m - 160 * m;
            for (int b = 0; b < 12; b++) {
                float k = Math.max(0f, Math.min(1f, prog * 1.6f - b * 0.05f));
                float bh = ((maxB == 0) ? 3 * m : Math.max(3 * m, 46 * m * blocks[b] / maxB)) * k;
                float bx = x0 + 13.3f * m * b;
                RectF r = new RectF(bx, 82 * m - bh, bx + 8 * m, 82 * m);
                if (b == pb) {
                    p.setColor(0x59FF0000);
                    p.setMaskFilter(new BlurMaskFilter(12 * m, BlurMaskFilter.Blur.NORMAL));
                    c.drawRoundRect(r, 3 * m, 3 * m, p);
                    p.setMaskFilter(null);
                    p.setColor(RED);
                } else {
                    p.setColor(0x57F2F0EA);
                }
                c.drawRoundRect(r, 3 * m, 3 * m, p);
            }
        }
    }
}
