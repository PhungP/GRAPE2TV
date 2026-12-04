package com.gathin.tvhome;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * The launcher's one look: Apple's "Liquid Glass". Tiles with generous corners, translucent glass pills and panels,
 * the sky and the glow behind Home. There is no longer a choice of styles (the stock look and the Sony Xperia look
 * were removed): every screen, dialog and panel follows this one.
 *
 * The look is a small preset of the same keys a theme's config.json carries ({@link #overlay}), plus a few things
 * config keys cannot say: the pill shapes, the panel shape and the tile corner radius.
 */
final class UiStyle {
    static final String LIQUID_GLASS = "liquid_glass";
    /** Kept so older call sites read the same: there is only one style. */
    static final String DEFAULT = LIQUID_GLASS;

    private static final float RADIUS_SCALE = 1.6f;

    private UiStyle() {
    }

    static String chosen(Context ctx) {
        return LIQUID_GLASS;
    }

    static float radiusScaleFor(String style) {
        return RADIUS_SCALE;
    }

    static void use(String style) {
        // nothing to remember: there is one style
    }

    static float radiusScale() {
        return RADIUS_SCALE;
    }

    /**
     * The theme's JSON with the look's keys laid over it. Keys that decide which apps appear and where
     * (dock_apps, columns, wallpaper ...) are never touched: the look changes how Home is drawn, not its content.
     * The result may be a new object even when no theme was pushed.
     */
    /** Prefs key: the colour overlays on top of the wallpaper (time-of-day tint, glow, shade). Default on. */
    static final String OVERLAY_KEY = "effects_overlay";

    static boolean overlayEffects(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getBoolean(OVERLAY_KEY, true);
    }

    static JSONObject overlay(Context ctx, JSONObject theme) {
        try {
            JSONObject out = theme == null ? new JSONObject() : new JSONObject(theme.toString());
            out.put("glass_style", Config.GLASS_LIQUID);
            out.put("background_color", "#0A0F1F");
            boolean effects = overlayEffects(ctx);
            // Off: nothing is laid over the wallpaper, so a photo shows in its own colours.
            out.put("sky_intensity", effects ? 60 : 0);
            out.put("ambient_glow", effects);
            if (!effects) out.put("cinematic_scrim", 0);
            out.put("app_glow", true);
            out.put("glow_style", "horizon");
            out.put("dock_glass", true);
            out.put("dock_even_padding", true);
            out.put("header_white", true);
            // Rows fade out under the clock, and a row the bottom edge would show only in part is hidden.
            out.put("fade_rows", true);
            out.put("focus_overshoot", false);
            // The dock always sits at the bottom edge, in both styles (it is no longer a setting).
            out.put("rows_below_dock", 0);
            if (InterfaceStyle.bottomDock(ctx)) {
                // One row pinned to the bottom edge that scrolls sideways: no vertical scroll can move it.
                out.put("dock_row", true);
                out.put("single_row", true);
                out.put("dock_band_all", true);
            }
            return out;
        } catch (JSONException e) {
            return theme;
        }
    }

    /** Pill background in the look. */
    static StateListDrawable pill(String style, float density) {
        float r = 21 * density;
        StateListDrawable list = new StateListDrawable();
        list.addState(new int[]{android.R.attr.state_focused},
                shape(new int[]{0xFFFFFFFF, 0xEBFFFFFF}, 0xFFFFFFFF, 1f * density, r));
        list.addState(new int[]{android.R.attr.state_activated},
                shape(new int[]{0x596EC1FF, 0x596EC1FF}, 0xFF6EC1FF, 1.5f * density, r));
        list.addState(new int[]{},
                shape(new int[]{0x42FFFFFF, 0x14FFFFFF}, 0x73FFFFFF, 1.2f * density, r));
        return list;
    }

    /** Background for the launcher's own floating panels (now playing); never null. */
    static GradientDrawable panel(String style, float density) {
        return shape(new int[]{0x6BFFFFFF, 0x24FFFFFF}, 0x99FFFFFF, 1.4f * density, 30 * density);
    }

    /** Accent for the progress bar and the play button's ring in the panels. */
    static int accent(String style) {
        return 0xFFFFFFFF;
    }

    private static GradientDrawable shape(int[] colors, int stroke, float strokePx, float radiusPx) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, colors);
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) d.setStroke(Math.max(1, Math.round(strokePx)), stroke);
        return d;
    }
}
