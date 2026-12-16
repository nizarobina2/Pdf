package com.pdfkit.app.util;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class Prefs {

    private static final String NAME = "pdfkit_prefs";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    public static void applyTheme(Context c) {
        int mode = sp(c).getInt("theme", THEME_SYSTEM);
        switch (mode) {
            case THEME_LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            case THEME_DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
                break;
        }
    }

    public static int getThemeMode(Context c) {
        return sp(c).getInt("theme", THEME_SYSTEM);
    }

    public static void setThemeMode(Context c, int mode) {
        sp(c).edit().putInt("theme", mode).apply();
        applyTheme(c);
    }

    public static boolean isPro(Context c) {
        return sp(c).getBoolean("pro", false);
    }

    public static void setPro(Context c, boolean pro) {
        sp(c).edit().putBoolean("pro", pro).apply();
    }

    public static String getProTx(Context c) {
        return sp(c).getString("pro_tx", null);
    }

    public static void setProTx(Context c, String tx) {
        sp(c).edit().putString("pro_tx", tx).apply();
    }

    public static boolean accessBannerDismissed(Context c) {
        return sp(c).getBoolean("access_banner_dismissed", false);
    }

    public static void dismissAccessBanner(Context c) {
        sp(c).edit().putBoolean("access_banner_dismissed", true).apply();
    }

    public static int getLastViewerPage(Context c, String uri) {
        return sp(c).getInt("viewer_pos_" + uri.hashCode(), 0);
    }

    public static void setLastViewerPage(Context c, String uri, int page) {
        sp(c).edit().putInt("viewer_pos_" + uri.hashCode(), page).apply();
    }

    public static void addRecent(Context c, String uri, String name) {
        try {
            JSONArray arr = new JSONArray(sp(c).getString("recents", "[]"));
            JSONArray next = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("u", uri);
            entry.put("n", name);
            entry.put("t", System.currentTimeMillis());
            next.put(entry);
            for (int i = 0; i < arr.length() && next.length() < 12; i++) {
                JSONObject o = arr.getJSONObject(i);
                if (!uri.equals(o.optString("u"))) next.put(o);
            }
            sp(c).edit().putString("recents", next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public static List<String[]> getRecents(Context c) {
        List<String[]> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(sp(c).getString("recents", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.add(new String[]{o.optString("u"), o.optString("n")});
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}
