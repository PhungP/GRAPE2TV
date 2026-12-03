package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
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
    private BaseAdapter adapter;
    private TextView fhd, uhd, status;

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

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xF0101214);
        int pad = Math.round(28 * d);
        root.setPadding(pad, Math.round(20 * d), pad, Math.round(12 * d));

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
        root.addView(header);

        status = new TextView(this);
        status.setTextColor(0xFFACB8C1);
        status.setTextSize(14);
        status.setPadding(0, Math.round(4 * d), 0, Math.round(10 * d));
        root.addView(status);

        GridView grid = new GridView(this);
        grid.setNumColumns(COLUMNS);
        grid.setHorizontalSpacing(Math.round(12 * d));
        grid.setVerticalSpacing(Math.round(12 * d));
        grid.setClipToPadding(false);
        grid.setPadding(Math.round(4 * d), Math.round(4 * d), Math.round(4 * d), Math.round(4 * d));
        grid.setSelector(android.R.color.transparent);
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        adapter = new Adapter(d);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, position, id) -> choose(items.get(position)));
        grid.setOnItemLongClickListener((p, v, position, id) -> {
            choose(items.get(position));
            return true;
        });
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        grid.requestFocus();

        if (mode == MODE_ONLINE) {
            for (int id : ONLINE_IDS) items.add(new Item(id, null));
            status.setText(R.string.gallery_online_hint);
            adapter.notifyDataSetChanged();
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

    private TextView chip(String text, float d) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setFocusable(true);
        t.setClickable(true);
        t.setBackgroundResource(R.drawable.settings_choice_bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Math.round(84 * d), Math.round(40 * d));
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
        fhd.setSelected(!k);
        uhd.setSelected(k);
    }

    // ---- the owner's pictures ---------------------------------------------------------------------

    private void loadLibrary() {
        items.clear();
        for (File f : WallpaperLibrary.images(this)) items.add(new Item(0, f));
        status.setText(items.isEmpty() ? getString(R.string.gallery_library_empty) : getString(R.string.gallery_library_hint));
        adapter.notifyDataSetChanged();
    }

    /** Ask what to do with one of the owner's pictures: show it now, delete it, or nothing. */
    private void libraryChoice(Item item) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.gallery_library_pick)
                .setItems(new CharSequence[]{getString(R.string.lib_use_now), getString(R.string.lib_delete)}, (dialog, which) -> {
                    if (which == 0) {
                        WallpaperLibrary.useNow(this, item.file);
                        setResult(RESULT_OK);
                        Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                        finish();
                    } else {
                        new AlertDialog.Builder(this)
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

    private final class Adapter extends BaseAdapter {
        private final float d;

        Adapter(float d) {
            this.d = d;
        }

        @Override public int getCount() { return items.size(); }
        @Override public Object getItem(int i) { return items.get(i); }
        @Override public long getItemId(int i) { return i; }

        @Override
        public View getView(int position, View convert, ViewGroup parent) {
            FrameLayout cell = (FrameLayout) convert;
            ImageView img;
            if (cell == null) {
                cell = new FrameLayout(WallpaperGalleryActivity.this);
                cell.setFocusable(true);
                cell.setClickable(true);   // OK on the remote clicks the focused cell itself
                cell.setOnClickListener(v -> {
                    Object pos = v.getTag();
                    if (pos instanceof Integer && (Integer) pos < items.size()) choose(items.get((Integer) pos));
                });
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0xFF1E2226);
                bg.setCornerRadius(10 * d);
                cell.setBackground(bg);
                img = new ImageView(WallpaperGalleryActivity.this);
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                img.setPadding(Math.round(3 * d), Math.round(3 * d), Math.round(3 * d), Math.round(3 * d));
                cell.addView(img, new FrameLayout.LayoutParams(-1, -1));
                cell.setOnFocusChangeListener((v, focused) -> {
                    GradientDrawable g = new GradientDrawable();
                    g.setCornerRadius(10 * d);
                    g.setColor(focused ? 0xFFFFFFFF : 0xFF1E2226);
                    v.setBackground(g);
                });
                cell.setLayoutParams(new GridView.LayoutParams(-1, Math.round(118 * d)));
            }
            cell.setTag(position);
            img = (ImageView) cell.getChildAt(0);
            Item item = items.get(position);
            final String key = item.key();
            img.setTag(key);
            Bitmap cached = thumbs.get(key);
            if (cached != null) {
                img.setImageBitmap(cached);
            } else {
                img.setImageDrawable(null);
                final ImageView target = img;
                pool.execute(() -> {
                    Bitmap b = loadThumb(item);
                    if (b == null) return;
                    thumbs.put(key, b);
                    main.post(() -> {
                        if (key.equals(target.getTag())) target.setImageBitmap(b);
                    });
                });
            }
            return cell;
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
