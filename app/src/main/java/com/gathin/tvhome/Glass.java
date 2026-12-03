package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.Window;

/**
 * Dialogs in the launcher's one look, Liquid Glass: a translucent glass window over the dimmed screen, white text,
 * a light-blue accent. Use {@link #builder} wherever an AlertDialog.Builder would be.
 */
final class Glass {
    private Glass() {
    }

    static AlertDialog.Builder builder(Context context) {
        return new GlassBuilder(context);
    }

    private static final class GlassBuilder extends AlertDialog.Builder {
        private final Context context;

        GlassBuilder(Context context) {
            super(context, R.style.GlassDialog);
            this.context = context;
        }

        @Override
        public AlertDialog create() {
            AlertDialog dialog = super.create();
            float density = context.getResources().getDisplayMetrics().density;
            Window window = dialog.getWindow();
            if (window != null) {
                // A dark tint under the glass, and a heavier dim of the screen behind: the text stays easy to read
                // whatever wallpaper shows through.
                GradientDrawable tint = new GradientDrawable();
                tint.setColor(0xF00A0F1F);
                tint.setCornerRadius(24 * density);
                window.setBackgroundDrawable(new LayerDrawable(new Drawable[]{tint, new LiquidGlassDrawable(24 * density, density)}));
                window.setDimAmount(0.75f);
            }
            return dialog;
        }
    }
}
