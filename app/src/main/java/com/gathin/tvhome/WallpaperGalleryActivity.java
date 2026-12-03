package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.ViewOutlineProvider;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * A grid of pictures, driven by the remote. Two kinds: {@link #MODE_ONLINE}: a hand-picked set of free landscape
 * photos (Lorem Picsum, Unsplash licence) fetched at the size chosen in the header (Full HD or 4K), the chosen one
 * becoming the wallpaper; {@link #MODE_LIBRARY}: the owner's own pictures (sent from a phone), each of which can be
 * shown now or deleted.
 */
public final class WallpaperGalleryActivity extends Activity {
    static final String EXTRA_MODE = "mode";
    static final int MODE_ONLINE = 0, MODE_LIBRARY = 1;

    /** Picsum photo ids of free landscapes, with a name each. */
    private static final int[] ONLINE_IDS = {10, 11, 15, 16, 17, 28, 29, 1015, 1016, 1018, 1036, 1039};

    private static final int COLUMNS = 4;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private LruCache<String, Bitmap> thumbs;
    private final List<Item> items = new ArrayList<>();
    private int mode;
    private boolean busy;
    private Adapter adapter;
    private RecyclerView grid;
    private TextView fhd, uhd, status, info;

    private static final class Item {
        final int picsumId;
        final File file;
        Item(int picsumId, File file) {
            this.picsumId = picsumId;
            this.file = file;
        }
        String key() {
            return file != null ? file.getPath() + file.lastModified() : "picsum" + picsumId;
        }
    }

    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getIntExtra(EXTRA_MODE, MODE_ONLINE);
        float d = getResources().getDisplayMetrics().density;
        thumbs = new LruCache<>(48);

        // Liquid Glass: a glass card over the blurred snapshot of Home that was taken as Settings opened.
        FrameLayout root = new FrameLayout(this);
        root.setBackground(BlurBackdrop.drawable(getResources(), BlurBackdrop.take()));
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(new LiquidGlassDrawable(26 * d, d));
        int pad = Math.round(24 * d);
        card.setPadding(pad, Math.round(18 * d), pad, Math.round(14 * d));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(-1, -1);
        int side = Math.round(40 * d), vert = Math.round(24 * d);
        cardLp.setMargins(side, vert, side, vert);
        root.addView(card, cardLp);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(mode == MODE_ONLINE ? R.string.gallery_online_title : R.string.gallery_library_title);
        title.setTextColor(Color.WHITE);
        title.setTextSize(22);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (mode == MODE_ONLINE) {
            fhd = chip(getString(R.string.quality_fhd), d);
            uhd = chip(getString(R.string.quality_4k), d);
            fhd.setOnClickListener(v -> setQuality(OnlineWallpaper.FHD));
            uhd.setOnClickListener(v -> setQuality(OnlineWallpaper.UHD));
            header.addView(fhd);
            header.addView(uhd);
            syncChips();
        }
        card.addView(header);

        status = new TextView(this);
        status.setTextColor(0xCCFFFFFF);
        status.setTextSize(14);
        status.setPadding(0, Math.round(4 * d), 0, Math.round(10 * d));
        card.addView(status);

        grid = new RecyclerView(this);
        grid.setLayoutManager(new GridLayoutManager(this, COLUMNS));
        grid.setClipToPadding(false);
        // Room around the cells for the focus ring and its zoom, so neither is cut off by the list's edge.
        int ring = Math.round(8 * d);
        grid.setPadding(ring, ring, ring, ring);
        grid.setItemAnimator(null);
        adapter = new Adapter(d);
        grid.setAdapter(adapter);
        card.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        if (mode == MODE_LIBRARY) {
            // The details of the photo that is focused or pointed at: name, size in pixels, file size, date.
            info = new TextView(this);
            info.setTextColor(0xE6FFFFFF);
            info.setTextSize(14);
            info.setSingleLine(true);
            info.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            info.setPadding(0, Math.round(8 * d), 0, 0);
            card.addView(info);
        }
        setContentView(root);
        // First focus goes to the first picture once it has been laid out.
        grid.post(() -> {
            RecyclerView.ViewHolder first = grid.findViewHolderForAdapterPosition(0);
            if (first != null) first.itemView.requestFocus();
            else grid.requestFocus();
        });

        if (mode == MODE_ONLINE) {
            for (int id : ONLINE_IDS) items.add(new Item(id, null));
            status.setText(R.string.gallery_online_hint);
            adapter.notifyDataSetChanged();
            focusFirst();
        } else {
            loadLibrary();
        }
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    /** Puts the focus on the first picture (after the grid has been filled and laid out). */
    private void focusFirst() {
        grid.post(() -> {
            RecyclerView.ViewHolder first = grid.findViewHolderForAdapterPosition(0);
            if (first != null) first.itemView.requestFocus();
        });
    }

    private TextView chip(String text, float d) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setBackground(UiStyle.pill(null, d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(84 * d), Math.round(42 * d));
        lp.setMarginStart(Math.round(8 * d));
        t.setLayoutParams(lp);
        return t;
    }

    private void setQuality(String q) {
        getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE).edit().putString(OnlineWallpaper.QUALITY_KEY, q).apply();
        syncChips();
    }

    private void syncChips() {
        boolean k = OnlineWallpaper.is4k(this);
        fhd.setActivated(!k);
        uhd.setActivated(k);
    }

    // ---- the owner's pictures ---------------------------------------------------------------------

    private void loadLibrary() {
        items.clear();
        for (File f : WallpaperLibrary.images(this)) items.add(new Item(0, f));
        status.setText(items.isEmpty() ? getString(R.string.gallery_library_empty) : getString(R.string.gallery_library_hint));
        adapter.notifyDataSetChanged();
        focusFirst();
    }

    /** Ask what to do with one of the owner's pictures: show it now, delete it, or nothing. */
    private void libraryChoice(Item item) {
        Glass.builder(this)
                .setTitle(R.string.gallery_library_pick)
                .setItems(new CharSequence[]{getString(R.string.lib_use_now), getString(R.string.lib_delete)}, (dialog, which) -> {
                    if (which == 0) {
                        WallpaperLibrary.useNow(this, item.file);
                        setResult(RESULT_OK);
                        Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                        finish();
                    } else {
                        Glass.builder(this)
                                .setMessage(R.string.lib_delete_confirm)
                                .setPositiveButton(R.string.lib_delete, (d2, w2) -> {
                                    WallpaperLibrary.delete(this, item.file);
                                    setResult(RESULT_OK);
                                    thumbs.evictAll();
                                    loadLibrary();
                                    Toast.makeText(this, R.string.lib_deleted, Toast.LENGTH_SHORT).show();
                                    if (items.isEmpty()) finish();
                                })
                                .setNegativeButton(android.R.string.cancel, null)
                                .show();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Shows the details of the photo in cell {@code v} (pointed at, or focused with the remote). */
    private void showInfo(View v) {
        if (info == null) return;
        int pos = grid.getChildAdapterPosition(v);
        if (pos < 0 || pos >= items.size() || items.get(pos).file == null) return;
        final File f = items.get(pos).file;
        pool.execute(() -> {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeFile(f.getPath(), o);
            String mp = String.format(java.util.Locale.US, "%.1f", o.outWidth * (double) o.outHeight / 1_000_000d);
            String size = android.text.format.Formatter.formatShortFileSize(this, f.length());
            String date = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT)
                    .format(new java.util.Date(f.lastModified()));
            String text = getString(R.string.photo_info, f.getName(), o.outWidth, o.outHeight, mp, size, date);
            main.post(() -> info.setText(text));
        });
    }

    // ---- choosing --------------------------------------------------------------------------------

    private void choose(Item item) {
        if (item.file != null) {
            libraryChoice(item);
            return;
        }
        if (busy) return;
        busy = true;
        status.setText(R.string.gallery_working);
        final android.content.Context app = getApplicationContext();
        final boolean k = OnlineWallpaper.is4k(this);
        pool.execute(() -> {
            boolean ok;
            ok = OnlineWallpaper.downloadCustom(app, "https://picsum.photos/id/" + item.picsumId
                    + (k ? "/3840/2160.jpg" : "/1920/1080.jpg"));
            final boolean done = ok;
            main.post(() -> {
                busy = false;
                if (isDestroyed()) return;
                if (done) {
                    setResult(RESULT_OK);
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    finish();
                } else {
                    status.setText(R.string.gallery_failed);
                }
            });
        });
    }

    // ---- grid ------------------------------------------------------------------------------------

    /** A cell: a glass tile; focused, it grows a little and gets a bright white ring so it is easy to see. */
    private StateListDrawable cellBackground(float d) {
        StateListDrawable list = new StateListDrawable();
        GradientDrawable focused = new GradientDrawable();
        focused.setCornerRadius(16 * d);
        focused.setColor(0x66FFFFFF);
        focused.setStroke(Math.round(4 * d), 0xFFFFFFFF);
        list.addState(new int[]{android.R.attr.state_focused}, focused);
        GradientDrawable idle = new GradientDrawable();
        idle.setCornerRadius(16 * d);
        idle.setColor(0x1AFFFFFF);
        idle.setStroke(Math.max(1, Math.round(d)), 0x40FFFFFF);
        list.addState(new int[]{}, idle);
        return list;
    }

    private final class Holder extends RecyclerView.ViewHolder {
        final ImageView img;

        Holder(FrameLayout cell, ImageView img) {
            super(cell);
            this.img = img;
        }
    }

    private final class Adapter extends RecyclerView.Adapter<Holder> {
        private final float d;

        Adapter(float d) {
            this.d = d;
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout cell = new FrameLayout(WallpaperGalleryActivity.this);
            cell.setFocusable(true);
            cell.setClickable(true);   // OK on the remote clicks the focused cell itself
            cell.setBackground(cellBackground(d));
            int inset = Math.round(5 * d);
            ImageView img = new ImageView(WallpaperGalleryActivity.this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setClipToOutline(true);
            img.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 12 * d);
                }
            });
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(-1, -1);
            ilp.setMargins(inset, inset, inset, inset);
            cell.addView(img, ilp);
            RecyclerView.LayoutParams lp = new RecyclerView.LayoutParams(-1, Math.round(122 * d));
            int gap = Math.round(6 * d);
            lp.setMargins(gap, gap, gap, gap);
            cell.setLayoutParams(lp);
            cell.setOnHoverListener((v, e) -> {
                if (e.getActionMasked() == android.view.MotionEvent.ACTION_HOVER_ENTER) showInfo(v);
                return false;
            });
            cell.setOnFocusChangeListener((v, focused) -> {
                if (focused) showInfo(v);
                v.animate().scaleX(focused ? 1.05f : 1f).scaleY(focused ? 1.05f : 1f).setDuration(120).start();
                // Above its neighbours while zoomed, or their edges would overlap the ring.
                v.setTranslationZ(focused ? 8 * d : 0f);
            });
            cell.setOnClickListener(v -> {
                int pos = grid.getChildAdapterPosition(v);
                if (pos >= 0 && pos < items.size()) choose(items.get(pos));
            });
            return new Holder(cell, img);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder h, int position) {
            Item item = items.get(position);
            final String key = item.key();
            h.img.setTag(key);
            Bitmap cached = thumbs.get(key);
            if (cached != null) {
                h.img.setImageBitmap(cached);
            } else {
                h.img.setImageDrawable(null);
                final ImageView target = h.img;
                pool.execute(() -> {
                    Bitmap b = loadThumb(item);
                    if (b == null) return;
                    thumbs.put(key, b);
                    main.post(() -> {
                        if (key.equals(target.getTag())) target.setImageBitmap(b);
                    });
                });
            }
        }
    }

    private Bitmap loadThumb(Item item) {
        try {
            if (item.file == null) {
                File f = new File(getCacheDir(), "gallery_" + item.picsumId + ".jpg");
                if (!f.isFile()) Net.download("https://picsum.photos/id/" + item.picsumId + "/480/270.jpg", f, 2L * 1024 * 1024, null);
                return BitmapFactory.decodeFile(f.getPath());
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(item.file.getPath(), o);
            int sample = 1;
            while (o.outWidth / (sample * 2) >= 480) sample *= 2;
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(item.file.getPath(), o);
        } catch (java.io.IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }
}
