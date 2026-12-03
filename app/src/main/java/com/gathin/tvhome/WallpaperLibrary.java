package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.File;
import java.util.List;

/**
 * The owner's own wallpaper library: pictures sent from a phone through the QR code, kept in the app's private
 * folder, and the on-TV switches for rotating through them (Launcher settings, Wallpaper). The rotation itself is
 * WallpaperPlayer's; this only says which pictures, how often and in what order.
 */
final class WallpaperLibrary {
    static final String ROTATE_KEY = "wallpaper_rotate";
    static final String INTERVAL_KEY = "wallpaper_interval";
    static final String ORDER_KEY = "wallpaper_rotate_order";
    static final int[] INTERVALS = {5, 10, 15, 30, 60};
    static final int DEFAULT_INTERVAL = 15;

    private WallpaperLibrary() {
    }

    static File dir(Context context) {
        return new File(context.getFilesDir(), "wallpaper_library");
    }

    static List<File> images(Context context) {
        return WallpaperRotation.images(dir(context));
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
    }

    /**
     * Turns "My wallpapers" on or off. They and the online sources are two ways to choose the picture, so turning
     * mine on switches the online source off.
     */
    static void setRotate(Context context, boolean on) {
        SharedPreferences.Editor e = prefs(context).edit().putBoolean(ROTATE_KEY, on);
        if (on) e.putString(OnlineWallpaper.KEY, OnlineWallpaper.OFF);
        e.apply();
    }

    static boolean rotateOn(Context context) {
        return prefs(context).getBoolean(ROTATE_KEY, false);
    }

    /** Rotation is on and there is something to rotate through. */
    static boolean active(Context context) {
        return rotateOn(context) && !images(context).isEmpty();
    }

    static int interval(Context context) {
        int minutes = prefs(context).getInt(INTERVAL_KEY, DEFAULT_INTERVAL);
        for (int allowed : INTERVALS) if (allowed == minutes) return minutes;
        return DEFAULT_INTERVAL;
    }

    static String order(Context context) {
        String order = prefs(context).getString(ORDER_KEY, WallpaperRotation.ORDER_SHUFFLE);
        return WallpaperRotation.validOrder(order) ? order : WallpaperRotation.ORDER_SHUFFLE;
    }

    /** The next interval in the 5, 10, 15, 30, 60 cycle. */
    static int nextInterval(int current) {
        for (int i = 0; i < INTERVALS.length; i++) {
            if (INTERVALS[i] == current) return INTERVALS[(i + 1) % INTERVALS.length];
        }
        return DEFAULT_INTERVAL;
    }

    /** Makes the next check change the picture at once (WallpaperPlayer treats a zero time as due). */
    static void changeNow(Context context) {
        context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).edit().putLong("changed", 0).apply();
    }

    /** Shows one library picture now (and keeps it for a whole interval), with "My wallpapers" switched on. */
    static void useNow(Context context, File picture) {
        setRotate(context, true);
        context.getSharedPreferences("wallpaper_rotation", Context.MODE_PRIVATE).edit()
                .putString("image", picture.getName()).putLong("changed", System.currentTimeMillis()).apply();
    }

    /** Deletes one picture; with the last one gone there is nothing to rotate, so "My wallpapers" turns off. */
    static boolean delete(Context context, File picture) {
        boolean ok = picture.delete();
        if (images(context).isEmpty()) setRotate(context, false);
        return ok;
    }

    /** Deletes every picture in the library; returns how many were removed. */
    static int clear(Context context) {
        int removed = 0;
        File[] files = dir(context).listFiles();
        if (files != null) {
            for (File f : files) if (f.isFile() && f.delete()) removed++;
        }
        return removed;
    }
}
