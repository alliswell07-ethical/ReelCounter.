package com.reelcounter.app;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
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
    private static final long SESSION_GAP = 10 * 60 * 1000L;
    private static final long FLASH_WINDOW = 20 * 60 * 1000L;
    private static final long OK_WINDOW = 20 * 60 * 1000L;
    private static final int CREAM = 0xFFF2F0EA;
    // TRIAL = true shows the caution after 10-14 reels for testing. Final build: false (170-270 reels).
    private static final boolean TRIAL = true;
    private static final long DWELL_MS = 1700;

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

    private int sessionCount = 0, sessionLimit = 0, flashAt = -1;
    private long lastCountMs = 0;
    private boolean cautionShown = false, flashing = false, flashFresh = false;
    private boolean flashOn = false;
    private View popup, blocker, flashView;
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
            boolean moved;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = lp.x; sy = lp.y; tx = e.getRawX(); ty = e.getRawY();
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - tx) > 20 || Math.abs(e.getRawY() - ty) > 20) moved = true;
                        if (moved) {
                            lp.x = sx + (int) (e.getRawX() - tx);
                            lp.y = sy + (int) (e.getRawY() - ty);
                            try { wm.updateViewLayout(bubble, lp); } catch (Exception ignored) {}
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (moved) sp.edit().putInt("x", lp.x).putInt("y", lp.y).apply();
                        else dumpDebug();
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

    private void rollDay() {
        String today = Store.date(0);
        if (!today.equals(lastDay)) {
            lastDay = today;
            seen.clear();
            pendingSig = null;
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
                    }, 400);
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

    // Counts only the reel that is visible on screen, and only after it stayed ~0.7 s.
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
            h.postDelayed(recheck, DWELL_MS + 50);
            return;
        }
        if (now - pendingSince >= DWELL_MS && seen.add(sig)) {
            Store.inc(this);
            refresh();
            onReelCounted();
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

    private void onReelCounted() {
        long now = System.currentTimeMillis();
        boolean fresh = false;
        if (now - lastCountMs > SESSION_GAP) {
            endSession();
            startSession();
            fresh = true;
        }
        sessionCount++;
        lastCountMs = now;
        if (fresh && now < Store.okUntil(this)) {
            cautionShown = true;
            showCaution();
            return;
        }
        if (flashAt > 0 && sessionCount >= flashAt) {
            flashAt = -1;
            startFlash(true);
        } else if (!cautionShown && sessionCount >= sessionLimit) {
            cautionShown = true;
            showCaution();
        }
    }

    private void startSession() {
        sessionCount = 0;
        cautionShown = false;
        flashAt = -1;
        sessionLimit = TRIAL ? 10 + rnd.nextInt(5) : 170 + rnd.nextInt(101);
    }

    private void endSession() {
        if (sessionCount >= 3) Store.addSession(this, sessionCount);
        sessionCount = 0;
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

        LinearLayout box = new LinearLayout(this);
        noDark(box);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(px(16), px(22), px(16), px(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xEB18181E);
        bg.setCornerRadius(px(26));
        box.setBackground(bg);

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
                flashAt = sessionCount + 3;
            }
        });
        ok.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                dismissPopup();
                Store.setOkUntil(ReelService.this, System.currentTimeMillis() + OK_WINDOW);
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

    // Alarm-type vibration, like games use, so the phone's touch-vibration setting does not block it.
    private void vib(int ms, int amp) {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            AudioAttributes aa = new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build();
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(ms, amp), aa);
            } else {
                v.vibrate(ms, aa);
            }
        } catch (Exception ignored) {}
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

    private final Runnable flashRunnable = new Runnable() {
        public void run() {
            if (!flashing || flashView == null) return;
            flashOn = !flashOn;
            flashView.setVisibility(flashOn ? View.VISIBLE : View.INVISIBLE);
            if (flashOn) vib(22, 70);
            h.postDelayed(this, 250);
        }
    };

    private void beginFullFlash() {
        if (!flashing) return;
        flashView = new View(this);
        noDark(flashView);
        flashView.setBackgroundColor(0xFFFFFFFF);
        flashView.setVisibility(View.INVISIBLE);
        WindowManager.LayoutParams fp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        try {
            wm.addView(flashView, fp);
        } catch (Exception e) {
            flashView = null;
            stopFlash();
            return;
        }
        flashOn = false;
        h.post(flashRunnable);
    }

    // Stops the flash everywhere. The 20 minute window starts when a fresh flash stops.
    private void stopFlash() {
        if (!flashing) return;
        flashing = false;
        h.removeCallbacks(beginRunnable);
        h.removeCallbacks(flashRunnable);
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
