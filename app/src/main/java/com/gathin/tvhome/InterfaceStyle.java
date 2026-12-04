package com.gathin.tvhome;

import android.content.Context;

/**
 * Which way Home is laid out, chosen in Settings → Appearance. "current" is the layout Home always had;
 * "bottom_dock" pins one row of apps to the bottom edge (it scrolls sideways, never up and down, so it cannot move
 * with the list or the mouse) and dims it when nobody touches the remote for a while. Anything else in the prefs
 * counts as "current". Only the chosen layout is ever built.
 */
final class InterfaceStyle {
    private InterfaceStyle() {
    }

    static final String KEY = "interface_style";
    static final String CURRENT = "current";
    static final String BOTTOM_DOCK = "bottom_dock";

    /** Prefs key: seconds without input before the bottom dock dims; 0 keeps it always bright. */
    static final String DIM_KEY = "dock_dim_seconds";
    static final int[] DIM_SECONDS = {0, 30, 60, 120};
    static final int DIM_DEFAULT = 60;

    static String normalize(String id) {
        return BOTTOM_DOCK.equals(id) ? BOTTOM_DOCK : CURRENT;
    }

    static String chosen(Context ctx) {
        return normalize(ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getString(KEY, CURRENT));
    }

    static boolean bottomDock(Context ctx) {
        return BOTTOM_DOCK.equals(chosen(ctx));
    }

    static int dimSeconds(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getInt(DIM_KEY, DIM_DEFAULT);
    }
}
