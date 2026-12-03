package com.gathin.tvhome;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * fade_rows: the rows fade out as they scroll up under the clock, instead of being cut off at the grid's top
 * edge. It erases the top of the grid's own picture, so whatever is behind Home (a wallpaper, the sky) shows
 * through; the grid draws into a hardware layer for that ({@link #attach}), or the erasing would punch through
 * the whole window. Android's own requiresFadingEdge draws its fade in the wrong place with this grid's
 * clipChildren=false, so it is not used. The fade grows in over the first pixels of scrolling, so the dock at
 * rest is untouched.
 */
final class TopFade extends RecyclerView.ItemDecoration {

    private final float length;
    /** Rows below this adapter position are hidden once the grid's bottom edge would show only part of them. */
    private final int cutFrom;
    private final float gap;
    private final Paint paint = new Paint();
    private float shaderHeight = -1f;
    /** Height of the grid's top part that lies behind the header; 0 keeps the fade at the grid's own top edge. */
    private int overlap;

    private TopFade(float length, int cutFrom, float gap) {
        this.length = length;
        this.cutFrom = cutFrom;
        this.gap = gap;
        paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));
    }

    /**
     * @param length  the top fade in pixels, 0 for none
     * @param cutFrom the first adapter position whose row is hidden when only part of its icon fits above the grid's
     *                bottom edge (the dock row's size, so the dock itself is never cut), or -1 to leave rows alone
     * @param gap     pixels of air kept above the first hidden row
     */
    static TopFade attach(RecyclerView grid, float length, int cutFrom, float gap) {
        grid.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        TopFade fade = new TopFade(length, cutFrom, gap);
        grid.addItemDecoration(fade);
        return fade;
    }

    /** The grid reaches this many pixels up behind the header: rows fade out over the last part of that. */
    void setOverlap(int px) {
        overlap = px;
    }

    /** How tall the fade is after scrolling {@code scrolled} pixels: nothing at rest, then up to {@code length}. */
    static float height(int scrolled, float length) {
        return Math.max(0f, Math.min(length, scrolled));
    }

    @Override
    public void onDrawOver(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        if (overlap > 0 && length > 0f) {
            // Rows scrolled up behind the clock: gone above the fade, fading in down to the header's bottom edge.
            if (parent.computeVerticalScrollOffset() > 0) {
                float len = Math.min(length, overlap);
                float top = overlap - len;
                if (top > 0f) {
                    paint.setShader(null);
                    c.drawRect(0f, 0f, parent.getWidth(), top, paint);
                }
                paint.setShader(new LinearGradient(0f, top, 0f, overlap, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
                c.drawRect(0f, top, parent.getWidth(), overlap, paint);
                shaderHeight = -1f;
            }
            if (cutFrom >= 0) cutPartialRows(c, parent);
            return;
        }
        float fade = length > 0f ? height(parent.computeVerticalScrollOffset(), length) : 0f;
        if (fade > 0f) {
            if (fade != shaderHeight) {
                paint.setShader(new LinearGradient(0f, 0f, 0f, fade, 0xFF000000, 0x00000000, Shader.TileMode.CLAMP));
                shaderHeight = fade;
            }
            c.drawRect(0f, 0f, parent.getWidth(), fade, paint);
        }
        if (cutFrom >= 0) cutPartialRows(c, parent);
    }

    /**
     * Erases the grid from the top of the first row whose icon would be cut by the bottom edge, so an icon is either
     * whole or not there (a sliver of the next row under the dock looked like a mistake). The erased rows are still
     * laid out and focusable: Down scrolls them into view, where they are whole.
     */
    private void cutPartialRows(Canvas c, RecyclerView parent) {
        int height = parent.getHeight();
        float cutTop = Float.MAX_VALUE;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int position = parent.getChildAdapterPosition(child);
            if (position < cutFrom) continue;
            View card = child.findViewById(R.id.card);
            int top = child.getTop() + (card != null ? card.getTop() : 0);
            int bottom = child.getTop() + (card != null ? card.getBottom() : child.getHeight());
            if (bottom > height && top < height) cutTop = Math.min(cutTop, top - gap);
        }
        if (cutTop < height) {
            paint.setShader(null);
            c.drawRect(0f, Math.max(0f, cutTop), parent.getWidth(), height, paint);
            shaderHeight = -1f;
        }
    }
}
