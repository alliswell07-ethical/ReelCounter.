package com.reelcounter.app;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

final class Store {
    static SharedPreferences sp(Context c) {
        return c.getSharedPreferences("reels", Context.MODE_PRIVATE);
    }

    static String date(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.getTime());
    }

    static String letter(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("EEE", Locale.US).format(cal.getTime()).substring(0, 1);
    }

    static int get(Context c, int daysAgo) {
        SharedPreferences s = sp(c);
        String d = date(daysAgo);
        String k = "n_" + d;
        if (!s.contains(k) && daysAgo == 0 && d.equals(s.getString("day", ""))) {
            int old = s.getInt("count", 0);
            s.edit().putInt(k, old).apply();
            return old;
        }
        return s.getInt(k, 0);
    }

    static int inc(Context c) {
        SharedPreferences s = sp(c);
        int v = get(c, 0) + 1;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String hk = "hd_" + date(0) + "_" + h;
        s.edit().putInt("n_" + date(0), v).putInt(hk, s.getInt(hk, 0) + 1).apply();
        return v;
    }

    static int hourDay(Context c, int daysAgo, int h) {
        return sp(c).getInt("hd_" + date(daysAgo) + "_" + h, 0);
    }

    static String dateLabel(int daysAgo) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -daysAgo);
        return new SimpleDateFormat("EEE, d MMM yy", Locale.US).format(cal.getTime());
    }

    static long flashUntil(Context c) {
        return sp(c).getLong("flashUntil", 0L);
    }

    static void setFlashUntil(Context c, long t) {
        sp(c).edit().putLong("flashUntil", t).apply();
    }

    static boolean okArmed(Context c) {
        return sp(c).getBoolean("okArmed", false);
    }

    static void setOkArmed(Context c, boolean v) {
        sp(c).edit().putBoolean("okArmed", v).apply();
    }

    static long testUntil(Context c) {
        return sp(c).getLong("testUntil", 0L);
    }

    static void setTestUntil(Context c, long t) {
        sp(c).edit().putLong("testUntil", t).apply();
    }

    static long okUntil(Context c) {
        return sp(c).getLong("okUntil", 0L);
    }

    static void setOkUntil(Context c, long t) {
        sp(c).edit().putLong("okUntil", t).apply();
    }

    static int[] history(Context c) {
        String s = sp(c).getString("hist", "");
        if (s.isEmpty()) return new int[0];
        String[] p = s.split(",");
        int[] r = new int[p.length];
        for (int i = 0; i < p.length; i++) r[i] = Integer.parseInt(p[i]);
        return r;
    }

    static void addSession(Context c, int n) {
        int[] h = history(c);
        StringBuilder sb = new StringBuilder();
        int start = Math.max(0, h.length - 14);
        for (int i = start; i < h.length; i++) sb.append(h[i]).append(',');
        sb.append(n);
        sp(c).edit().putString("hist", sb.toString()).apply();
    }
}
