package com.gathin.tvhome;

import android.content.Context;

/**
 * How far Home keeps its boxes (clock, calendar, weather, the top buttons, the dock) from the screen's edges, and
 * the optional black strip along the bottom edge that hides a TV panel's glitch there. Chosen in Settings, kept in
 * the launcher's prefs; the defaults are what Home always used. All values are dp.
 */
final class ScreenMargins {
    private ScreenMargins() {
    }

    static final String TOP_KEY = "margin_top_dp";
    static final String SIDE_KEY = "margin_side_dp";
    static final String BOTTOM_KEY = "margin_bottom_dp";
    static final String MASK_KEY = "bottom_mask_dp";

    static final int[] TOP = {0, 8, 16, 26, 40};
    static final int[] SIDE = {16, 32, 56, 80, 100};
    static final int[] BOTTOM = {0, 12, 24, 40};
    static final int[] MASK = {0, 6, 12, 20, 30};

    static final int TOP_DEFAULT = 26;
    static final int SIDE_DEFAULT = 56;
    static final int BOTTOM_DEFAULT = 0;
    static final int MASK_DEFAULT = 0;

    private static int get(Context ctx, String key, int def) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getInt(key, def);
    }

    static int top(Context ctx) { return get(ctx, TOP_KEY, TOP_DEFAULT); }
    static int side(Context ctx) { return get(ctx, SIDE_KEY, SIDE_DEFAULT); }
    static int bottom(Context ctx) { return get(ctx, BOTTOM_KEY, BOTTOM_DEFAULT); }
    static int mask(Context ctx) { return get(ctx, MASK_KEY, MASK_DEFAULT); }

    /** The option after {@code current} in {@code options}, wrapping round (an unknown value starts at the first). */
    static int next(int[] options, int current) {
        for (int i = 0; i < options.length; i++) {
            if (options[i] == current) return options[(i + 1) % options.length];
        }
        return options[0];
    }
}
