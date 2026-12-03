package com.gathin.tvhome;

import android.app.AlertDialog;
import android.content.Context;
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
                window.setBackgroundDrawable(new LiquidGlassDrawable(24 * density, density));
                window.setDimAmount(0.55f);
            }
            return dialog;
        }
    }
}
