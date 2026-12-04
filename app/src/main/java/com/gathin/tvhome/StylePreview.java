package com.gathin.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** A small schematic of a Home layout for the style picker: screen, top bar, and where the dock sits. */
final class StylePreview extends View {
    private final boolean bottomDock;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    StylePreview(Context context, boolean bottomDock) {
        super(context);
        this.bottomDock = bottomDock;
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), d = getResources().getDisplayMetrics().density;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF0F1530);
        r.set(0, 0, w, h);
        c.drawRoundRect(r, 6 * d, 6 * d, paint);
        paint.setColor(0x99FFFFFF);   // the clock and the top buttons
        r.set(w * 0.06f, h * 0.08f, w * 0.2f, h * 0.18f);
        c.drawRoundRect(r, 2 * d, 2 * d, paint);
        r.set(w * 0.74f, h * 0.08f, w * 0.94f, h * 0.18f);
        c.drawRoundRect(r, 2 * d, 2 * d, paint);
        float bandTop = bottomDock ? h * 0.74f : h * 0.46f;
        float bandH = h * 0.2f;
        paint.setColor(0x33FFFFFF);
        r.set(w * 0.05f, bandTop, w * 0.95f, bandTop + bandH);
        c.drawRoundRect(r, 5 * d, 5 * d, paint);
        drawTiles(c, bandTop + bandH * 0.18f, bandH * 0.64f, d);
        if (!bottomDock) drawTiles(c, h * 0.74f, h * 0.15f, d);   // the grid under the dock
    }

    private void drawTiles(Canvas c, float top, float height, float d) {
        float w = getWidth();
        paint.setColor(0xCC8AD0FF);
        for (int i = 0; i < 6; i++) {
            float left = w * (0.09f + i * 0.145f);
            r.set(left, top, left + w * 0.11f, top + height);
            c.drawRoundRect(r, 2 * d, 2 * d, paint);
        }
    }
}
