package com.reelcounter.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;

public class ReelService extends AccessibilityService {
    private static final String IG = "com.instagram.android";
    private static final long DWELL_MS = 700;                    // a reel counts after 0.7 s on screen
    private static final long SESSION_GAP = 20 * 60 * 1000L;     // 20 min without a counted reel = new sitting
    private static final long FLASH_WINDOW = 20 * 60 * 1000L;
    private static final long OK_WINDOW = 20 * 60 * 1000L;
    private static final long TEST_WINDOW = 30 * 60 * 1000L;
    private static final int CREAM = 0xFFF2F0EA;

    private WindowManager wm;
    private FrameLayout bubble;
    private FrameLayout disc;
    private TextView num;
    private GradientDrawable discBg;
    private WindowManager.LayoutParams lp;
    private SharedPreferences sp;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final Rect rect = new Rect();
    private boolean shown = false;
    private boolean checkPending = false;
    private String pendingSig = null;
    private long pendingSince = 0;
    private String lastDay = "";
    private final Set<String> seen = new HashSet<>();

    private float sc = 1.6f;
    private float dens = 2.6f;
    private int screenW = 1080, screenH = 2400;

    // caution target is a daily-total number; the circle itself never restarts
    private int cautionTotal = -1;
    private int flashAtTotal = -1;
    private long lastCountMs = 0;
    private boolean flashing = false, flashFresh = false, flashOn = false;
    private View popup, blocker, flashView, msgView;
    private SurfaceView flashSurface;
    private SurfaceHolder flashHolder;
    private boolean surfaceReady = false, surfaceFailed = false;
    private BroadcastReceiver screenOff;

    private static class Cand {
        boolean ctx;
        String author;
        String caption;
        String comment;
        String save;
        String share;
    }

    private int px(float m) { return Math.round(m * sc * dens); }

    private void noDark(View v) {
        if (Build.VERSION.SDK_INT >= 29) v.setForceDarkAllowed(false);
        try {
            View.class.getMethod("setForceInvertColor", boolean.class).invoke(v, false);
        } catch (Exception ignored) {}
    }

    private Typeface wt(int w) {
        if (Build.VERSION.SDK_INT >= 28) return Typeface.create(Typeface.DEFAULT, w, false);
        return w >= 600 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT;
    }

    private TextView tv(String t, float size, int color, int weight) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * sc * dens);
        v.setTextColor(color);
        v.setTypeface(wt(weight));
        v.setIncludeFontPadding(false);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private boolean testActive() {
        return System.currentTimeMillis() < Store.testUntil(this);
    }

    private int pickGap() {
        return testActive() ? 10 + rnd.nextInt(5) : 170 + rnd.nextInt(101);
    }

    @Override
    protected void onServiceConnected() {
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        sp = Store.sp(this);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        dens = dm.density;
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        sc = Math.min((dm.widthPixels / dens) / 236f, ((dm.heightPixels / dens) - 80f) / 520f);

        bubble = new FrameLayout(this);
        noDark(bubble);
        disc = new FrameLayout(this);
        noDark(disc);
        discBg = new GradientDrawable();
        discBg.setShape(GradientDrawable.OVAL);
        discBg.setColor(0xA6111114);
        disc.setBackground(discBg);
        num = tv("", 16, CREAM, 600);
        noDark(num);
        disc.addView(num, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(px(36), px(36), Gravity.CENTER);
        bubble.addView(disc, dlp);

        lp = new WindowManager.LayoutParams(px(44), px(44),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = sp.getInt("x", dm.widthPixels / 2 - px(22));
        lp.y = sp.getInt("y", px(20));

        bubble.setOnTouchListener(new View.OnTouchListener() {
            int sx, sy;
            float tx, ty;
            boolean moved, longFired;
            final Runnable longPress = new Runnable() {
                public void run() {
                    if (!moved) {
                        longFired = true;
                        toggleTest();
                    }
                }
            };
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = lp.x; sy = lp.y; tx = e.getRawX(); ty = e.getRawY();
                        moved = false;
                        longFired = false;
                        h.postDelayed(longPress, 800);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - tx) > 20 || Math.abs(e.getRawY() - ty) > 20) {
                            moved = true;
                            h.removeCallbacks(longPress);
                        }
                        if (moved) {
                            lp.x = sx + (int) (e.getRawX() - tx);
                            lp.y = sy + (int) (e.getRawY() - ty);
                            try { wm.updateViewLayout(bubble, lp); } catch (Exception ignored) {}
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        h.removeCallbacks(longPress);
                        if (moved) sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                        else if (!longFired) dumpDebug();
                        return true;
                }
                return false;
            }
        });

        screenOff = new BroadcastReceiver() {
            public void onReceive(Context c, Intent i) { stopFlash(); }
        };
        registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));

        h.postDelayed(new Runnable() {
            public void run() {
                if (shown) refresh();
                h.postDelayed(this, 30000);
            }
        }, 30000);
    }

    // Hidden test switch: long-press the circle. Caution then comes after 10-14 reels for 30 minutes.
    private void toggleTest() {
        boolean on = !testActive();
        Store.setTestUntil(this, on ? System.currentTimeMillis() + TEST_WINDOW : 0L);
        cautionTotal = Store.get(this, 0) + pickGap();
        vib(30, 90);
        Toast.makeText(this, on ? "Test mode ON for 30 min" : "Test mode OFF", Toast.LENGTH_SHORT).show();
    }

    private void rollDay() {
        String today = Store.date(0);
        if (!today.equals(lastDay)) {
            lastDay = today;
            seen.clear();
            pendingSig = null;
            lastCountMs = 0;
            cautionTotal = -1;
            flashAtTotal = -1;
        }
    }

    private void refresh() {
        rollDay();
        int c = Store.get(this, 0);
        final String t = String.valueOf(c);
        float size = c >= 1000 ? 11 : (c >= 100 ? 13 : 16);
        num.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * sc * dens);
        CharSequence cur = num.getText();
        if (shown && cur != null && cur.length() > 0 && !t.contentEquals(cur)) {
            num.animate().cancel();
            num.animate().translationY(-px(8)).alpha(0f).setDuration(90).withEndAction(new Runnable() {
                public void run() {
                    num.setText(t);
                    num.setTranslationY(px(8));
                    num.animate().translationY(0f).alpha(1f).setDuration(150).start();
                }
            }).start();
            disc.animate().cancel();
            disc.animate().scaleX(1.06f).scaleY(1.06f).setDuration(90).withEndAction(new Runnable() {
                public void run() {
                    disc.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
                }
            }).start();
        } else {
            num.setText(t);
        }
    }

    private void show() {
        if (!shown) {
            try {
                wm.addView(bubble, lp);
                shown = true;
                bubble.setAlpha(0f);
                disc.setScaleX(0.9f);
                disc.setScaleY(0.9f);
                bubble.animate().alpha(1f).setDuration(180).start();
                disc.animate().scaleX(1f).scaleY(1f).setDuration(180)
                        .setInterpolator(new DecelerateInterpolator()).start();
            } catch (Exception ignored) {}
        }
        refresh();
    }

    private void hide() {
        stopFlash();
        dismissPopup();
        pendingSig = null;
        if (shown) {
            try { wm.removeView(bubble); } catch (Exception ignored) {}
            shown = false;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null || bubble == null) return;
        String pkg = e.getPackageName().toString();
        int type = e.getEventType();

        if (pkg.equals(IG)) {
            if (!shown) {
                show();
                if (System.currentTimeMillis() < Store.flashUntil(this)) startFlash(false);
            }
            if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED
                    || type == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                    || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                if (!checkPending) {
                    checkPending = true;
                    h.postDelayed(new Runnable() {
                        public void run() {
                            checkPending = false;
                            checkReel();
                        }
                    }, 300);
                }
            }
        } else if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && !pkg.equals(getPackageName())
                && !pkg.contains("inputmethod")
                && !pkg.contains("systemui")) {
            hide();
        }
    }

    private final Runnable recheck = new Runnable() {
        public void run() { checkReel(); }
    };

    // The reel visible on screen counts once it has stayed 0.7 s. The same reel never counts twice.
    private void checkReel() {
        rollDay();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null || !IG.contentEquals(root.getPackageName())) return;
        Cand c = new Cand();
        walk(root, c, new int[]{0}, false);
        if (!c.ctx || c.author == null) { pendingSig = null; return; }
        String sig = signature(c);
        long now = System.currentTimeMillis();
        if (!sig.equals(pendingSig)) {
            pendingSig = sig;
            pendingSince = now;
            h.removeCallbacks(recheck);
            h.postDelayed(recheck, DWELL_MS + 30);
            return;
        }
        if (now - pendingSince < DWELL_MS) return;
        if (seen.add(sig)) {
            Store.inc(this);
            refresh();
            onReelCounted();
        }
        // After OK: for 20 minutes the caution returns on the first reel you stay on, even a reel you saw before.
        if (Store.okArmed(this) && popup == null) {
            if (now < Store.okUntil(this)) {
                Store.setOkArmed(this, false);
                showCaution();
            } else {
                Store.setOkArmed(this, false);
            }
        }
    }

    private String signature(Cand c) {
        if (c.caption != null) return c.author + "|" + c.caption;
        return c.author + "|" + c.comment + "|" + c.save + "|" + c.share;
    }

    private void walk(AccessibilityNodeInfo n, Cand c, int[] budget, boolean inCap) {
        if (n == null || budget[0]++ > 4000) return;
        n.getBoundsInScreen(rect);
        int cy = rect.centerY(), cx = rect.centerX();
        boolean on = n.isVisibleToUser() && cy > 0 && cy < screenH && cx >= 0 && cx <= screenW;
        String id0 = n.getViewIdResourceName();
        boolean cap = inCap || (id0 != null && id0.contains("clips_caption"));
        if (on) {
            String id = id0;
            CharSequence desc = n.getContentDescription();
            CharSequence text = n.getText();
            if (id != null && (id.contains("clips_viewer") || id.contains("clips_expanded_touch_view"))) {
                c.ctx = true;
            }
            String a = null;
            if (id != null && id.contains("clips_author_username")) {
                if (text != null) a = text.toString();
                else if (desc != null) a = desc.toString();
            } else if (desc != null && desc.toString().startsWith("Profile picture of ")) {
                a = desc.toString().substring(19);
            }
            if (a != null && !a.isEmpty()) {
                c.author = a;
                c.caption = null;
                c.comment = null;
                c.save = null;
                c.share = null;
            }
            if (c.author != null) {
                String d = desc == null ? "" : desc.toString();
                if (d.startsWith("Comment number is ")) c.comment = d;
                else if (d.startsWith("Save number is ")) c.save = d;
                else if (d.startsWith("Reshare number is ")) c.share = d;
                if (cap && c.caption == null) {
                    CharSequence ct = text != null ? text : desc;
                    if (ct != null && ct.toString().trim().length() > 0) {
                        String s = ct.toString().trim();
                        c.caption = s.substring(0, Math.min(s.length(), 40));
                    }
                }
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), c, budget, cap);
    }

    // Called once per newly counted reel.
    private void onReelCounted() {
        long now = System.currentTimeMillis();
        int total = Store.get(this, 0);
        if (now - lastCountMs > SESSION_GAP || cautionTotal < 0) {
            cautionTotal = (total - 1) + pickGap();
        }
        lastCountMs = now;
        if (flashAtTotal > 0 && total >= flashAtTotal) {
            flashAtTotal = -1;
            startFlash(true);
            return;
        }
        if (cautionTotal > 0 && total >= cautionTotal && popup == null) {
            cautionTotal = total + pickGap();
            showCaution();
        }
    }

    private TextView button(String t, int bg, int fg) {
        final TextView b = tv(t, 12, fg, 600);
        b.setLetterSpacing(0.03f);
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(px(22));
        b.setBackground(g);
        noDark(b);
        b.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getAction();
                if (a == MotionEvent.ACTION_DOWN) {
                    b.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    b.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                }
                return false;
            }
        });
        return b;
    }

    private void showCaution() {
        if (popup != null || !shown) return;
        String[] p = Lines.popup();

        View bl = new View(this);
        noDark(bl);
        bl.setBackgroundColor(0x59000000);
        bl.setOnTouchListener(new View.OnTouchListener() {
            public boolean onTouch(View v, MotionEvent e) { return true; }
        });
        WindowManager.LayoutParams bp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        try {
            wm.addView(bl, bp);
            blocker = bl;
            bl.setAlpha(0f);
            bl.animate().alpha(1f).setDuration(200).start();
        } catch (Exception ignored) {}

        LinearLayout box = glassBox();
        TextView c = tv("CAUTION", 11, 0x99F2F0EA, 600);
        c.setLetterSpacing(0.14f);
        box.addView(c);
        TextView t = tv(p[0], 18, CREAM, 600);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = px(10);
        box.addView(t, tl);
        TextView m = tv(p[1], 13, 0x99F2F0EA, 500);
        m.setMaxLines(2);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
        ml.topMargin = px(6);
        box.addView(m, ml);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView more = button("ONE MORE", 0xFFFF0000, 0xFFFFFFFF);
        TextView ok = button("OK", CREAM, 0xFF18181E);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, px(44), 1f);
        l1.rightMargin = px(5);
        LinearLayout.LayoutParams l2 = new LinearLayout.LayoutParams(0, px(44), 1f);
        l2.leftMargin = px(5);
        row.addView(more, l1);
        row.addView(ok, l2);
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
        rl.topMargin = px(20);
        box.addView(row, rl);

        more.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dismissPopup();
                Store.setOkUntil(ReelService.this, 0L);
                Store.setOkArmed(ReelService.this, false);
                flashAtTotal = Store.get(ReelService.this, 0) + 3;
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dismissPopup();
                Store.setOkUntil(ReelService.this, System.currentTimeMillis() + OK_WINDOW);
                Store.setOkArmed(ReelService.this, true);
                lastCountMs = 0;
                performGlobalAction(GLOBAL_ACTION_HOME);
            }
        });

        WindowManager.LayoutParams pl = new WindowManager.LayoutParams(px(208),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        pl.gravity = Gravity.CENTER;
        pl.y = -px(30);
        try {
            wm.addView(box, pl);
            popup = box;
            box.setAlpha(0f);
            box.setScaleX(0.95f);
            box.setScaleY(0.95f);
            box.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } catch (Exception ignored) {}
        vib(35, 100);
    }

    private LinearLayout glassBox() {
        LinearLayout box = new LinearLayout(this);
        noDark(box);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(16), px(22), px(16), px(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEB18181E);
        bg.setCornerRadius(px(26));
        box.setBackground(bg);
        return box;
    }

    // Short message in the middle, same style as the caution card. Shown only if the flash or vibration cannot run.
    private void showMsg(String title, String sub) {
        if (msgView != null) return;
        LinearLayout box = glassBox();
        box.addView(tv(title, 18, CREAM, 600));
        TextView s = tv(sub, 13, 0x99F2F0EA, 500);
        s.setMaxLines(2);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
        sl.topMargin = px(6);
        box.addView(s, sl);
        box.setPadding(px(16), px(20), px(16), px(20));
        WindowManager.LayoutParams mp = new WindowManager.LayoutParams(px(208),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT);
        mp.gravity = Gravity.CENTER;
        try {
            wm.addView(box, mp);
            msgView = box;
            box.setAlpha(0f);
            box.animate().alpha(1f).setDuration(200).start();
            final View mv = box;
            h.postDelayed(new Runnable() {
                public void run() {
                    mv.animate().alpha(0f).setDuration(200).withEndAction(new Runnable() {
                        public void run() {
                            try { wm.removeView(mv); } catch (Exception ignored) {}
                            if (msgView == mv) msgView = null;
                        }
                    }).start();
                }
            }, 3000);
        } catch (Exception ignored) {}
    }

    private void dismissPopup() {
        final View p = popup, bl = blocker;
        popup = null;
        blocker = null;
        if (p != null) {
            p.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(150)
                    .withEndAction(new Runnable() {
                        public void run() {
                            try { wm.removeView(p); } catch (Exception ignored) {}
                        }
                    }).start();
        }
        if (bl != null) {
            bl.animate().alpha(0f).setDuration(150).withEndAction(new Runnable() {
                public void run() {
                    try { wm.removeView(bl); } catch (Exception ignored) {}
                }
            }).start();
        }
    }

    // Alarm-type vibration. Whether Android lets it through when "Use vibration & haptics" is off is up to the phone.
    private boolean vib(int ms, int amp) {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v == null || !v.hasVibrator()) return false;
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp), aa);
            } else {
                v.vibrate(ms, aa);
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private final Runnable beginRunnable = new Runnable() {
        public void run() { beginFullFlash(); }
    };

    private void startFlash(boolean fresh) {
        if (flashing) return;
        flashing = true;
        flashFresh = fresh;
        show();
        GradientDrawable w = new GradientDrawable();
        w.setShape(GradientDrawable.OVAL);
        w.setColor(Color.WHITE);
        disc.setBackground(w);
        num.setTextColor(0xFF18181E);
        h.postDelayed(beginRunnable, 500);
    }

    private void paint(boolean on) {
        if (flashHolder == null || !surfaceReady) return;
        Canvas c = null;
        try {
            c = flashHolder.lockCanvas();
            if (c != null) {
                if (on) c.drawColor(Color.WHITE);
                else c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
            }
        } catch (Exception e) {
            surfaceFailed = true;
        } finally {
            if (c != null) {
                try { flashHolder.unlockCanvasAndPost(c); } catch (Exception ignored) {}
            }
        }
    }

    private final Runnable flashRunnable = new Runnable() {
        public void run() {
            if (!flashing) return;
            flashOn = !flashOn;
            if (flashSurface != null && !surfaceFailed) {
                paint(flashOn);
            } else if (flashView != null) {
                flashView.setVisibility(flashOn ? View.VISIBLE : View.INVISIBLE);
            }
            if (flashOn) vib(22, 70);
            h.postDelayed(this, 250);
        }
    };

    private WindowManager.LayoutParams fullScreenParams() {
        int fw, fh;
        if (Build.VERSION.SDK_INT >= 30) {
            Rect b = wm.getMaximumWindowMetrics().getBounds();
            fw = b.width();
            fh = b.height();
        } else {
            DisplayMetrics m = new DisplayMetrics();
            wm.getDefaultDisplay().getRealMetrics(m);
            fw = m.widthPixels;
            fh = m.heightPixels;
        }
        WindowManager.LayoutParams fp = new WindowManager.LayoutParams(fw, fh,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        fp.gravity = Gravity.TOP | Gravity.START;
        fp.x = 0;
        fp.y = 0;
        if (Build.VERSION.SDK_INT >= 28) {
            fp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return fp;
    }

    // The white is drawn straight onto a SurfaceView, so Android's dark mode cannot invert it.
    private void beginFullFlash() {
        if (!flashing) return;
        surfaceReady = false;
        surfaceFailed = false;
        try {
            flashSurface = new SurfaceView(this);
            flashSurface.setZOrderOnTop(true);
            flashSurface.getHolder().setFormat(PixelFormat.TRANSLUCENT);
            flashSurface.getHolder().addCallback(new SurfaceHolder.Callback() {
                public void surfaceCreated(SurfaceHolder holder) {
                    flashHolder = holder;
                    surfaceReady = true;
                }
                public void surfaceChanged(SurfaceHolder holder, int f, int w, int hh) {}
                public void surfaceDestroyed(SurfaceHolder holder) { surfaceReady = false; }
            });
            wm.addView(flashSurface, fullScreenParams());
        } catch (Exception e) {
            flashSurface = null;
            surfaceFailed = true;
        }
        if (flashSurface == null) {
            flashView = new View(this);
            noDark(flashView);
            flashView.setBackgroundColor(0xFFFFFFFF);
            flashView.setVisibility(View.INVISIBLE);
            try {
                wm.addView(flashView, fullScreenParams());
            } catch (Exception e) {
                flashView = null;
                showMsg("Flash blocked", "Android said no. Restart Reel Count.");
                stopFlash();
                return;
            }
        }
        flashOn = false;
        h.post(flashRunnable);

        Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
        boolean hapticsOff = false;
        try {
            hapticsOff = Settings.System.getInt(getContentResolver(), "haptic_feedback_enabled", 1) == 0;
        } catch (Exception ignored) {}
        if (v == null || !v.hasVibrator()) {
            showMsg("No buzz", "This phone can't vibrate.");
        } else if (hapticsOff) {
            showMsg("Buzz is off", "Turn on vibration & haptics in Settings.");
        }
    }

    // Stops the flash everywhere. The 20 minute window starts when a fresh flash stops.
    private void stopFlash() {
        if (!flashing) return;
        flashing = false;
        h.removeCallbacks(beginRunnable);
        h.removeCallbacks(flashRunnable);
        if (flashSurface != null) {
            try { wm.removeView(flashSurface); } catch (Exception ignored) {}
            flashSurface = null;
            flashHolder = null;
            surfaceReady = false;
        }
        if (flashView != null) {
            try { wm.removeView(flashView); } catch (Exception ignored) {}
            flashView = null;
        }
        disc.setBackground(discBg);
        num.setTextColor(CREAM);
        if (flashFresh) {
            Store.setFlashUntil(this, System.currentTimeMillis() + FLASH_WINDOW);
            flashFresh = false;
        }
    }

    private void dumpDebug() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        collectIds(root, ids, new int[]{0});
        Cand c = new Cand();
        walk(root, c, new int[]{0}, false);
        String info = "Counter sees: " + c.author + " | "
                + (c.caption == null ? "no caption" : c.caption)
                + " | viewer: " + (c.ctx ? "yes" : "no")
                + " | counted today: " + Store.get(this, 0);
        String out = info + "\n" + String.join("\n", ids);
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("screen", out));
            Toast.makeText(this, info, Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {}
    }

    private void collectIds(AccessibilityNodeInfo n, LinkedHashSet<String> ids, int[] budget) {
        if (n == null || budget[0]++ > 3000) return;
        String id = n.getViewIdResourceName();
        if (id != null) ids.add(id.replace("com.instagram.android:id/", ""));
        CharSequence d = n.getContentDescription();
        if (d != null && d.length() < 40) ids.add("desc: " + d);
        for (int i = 0; i < n.getChildCount(); i++) collectIds(n.getChild(i), ids, budget);
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent i) {
        hide();
        try { unregisterReceiver(screenOff); } catch (Exception ignored) {}
        return super.onUnbind(i);
    }
}
