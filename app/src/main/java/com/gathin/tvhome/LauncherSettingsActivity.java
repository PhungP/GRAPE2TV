package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Remote-friendly settings owned by the launcher; system settings stay one row away. */
public final class LauncherSettingsActivity extends Activity {
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(LauncherLocale.wrap(base));   // locale
    }

    /** Where the gear is (set by Home as it opens this screen): the card hangs under it, at the right edge. */
    private static int anchorBottomPx = -1, anchorEndPx = -1;

    static void anchorTo(View gear, View home) {
        int[] g = new int[2], h = new int[2];
        gear.getLocationOnScreen(g);
        home.getLocationOnScreen(h);
        anchorBottomPx = g[1] + gear.getHeight() + Math.round(6 * gear.getResources().getDisplayMetrics().density);
        anchorEndPx = Math.max(0, home.getWidth() - (g[0] - h[0] + gear.getWidth()));
    }

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private final TextView[] rowChoices = new TextView[4];
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};
    private final TextView[] dockChoices = new TextView[DOCK_OPACITIES.length];
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private TextView wallpaperChoice;
    private TextView animationsChoice;
    private TextView advancedChoice;
    private TextView followThemeChoice;
    private TextView openOnStartChoice;
    private TextView styleChoice;
    private TextView weatherChoice;
    private TextView weatherPlaceChoice;
    private TextView nowPlayingChoice;
    private TextView onlineWallpaperChoice;
    private TextView wallpaperQualityChoice;
    private TextView rotateChoice;
    private TextView calendarChoice;
    private TextView screensaverChoice;
    private TextView updateChoice;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean busyUpdating;
    private int columns;
    private int rowsBelowDock;
    private int dockOpacity;
    private String clockFormat;
    private boolean animations;
    private boolean advancedEffects;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_launcher_settings);
        // A compact Liquid Glass card over the blurred snapshot of Home that MainActivity took as it opened this screen.
        float density = getResources().getDisplayMetrics().density;
        findViewById(R.id.settingsRoot).setBackground(BlurBackdrop.drawable(getResources(), BlurBackdrop.take()));
        View card = findViewById(R.id.settingsCard);
        card.setBackground(UiStyle.XPERIA.equals(UiStyle.chosen(this)) ? UiStyle.panel(UiStyle.XPERIA, density)
                : new LiquidGlassDrawable(22 * density, density));
        if (anchorBottomPx > 0) {
            android.widget.FrameLayout.LayoutParams lp = (android.widget.FrameLayout.LayoutParams) card.getLayoutParams();
            lp.topMargin = anchorBottomPx;
            lp.setMarginEnd(Math.max(Math.round(8 * density), anchorEndPx));
            card.setLayoutParams(lp);
        }
        setUpGroups();
        choices = getSharedPreferences(Config.SETTINGS_NAME, MODE_PRIVATE);
        Config config = Config.load(this);
        View reorderChoice = findViewById(R.id.reorderChoice);
        reorderChoice.setVisibility(config.launcherSettingsButton ? View.VISIBLE : View.GONE);
        reorderChoice.setOnClickListener(v -> {
            setResult(RESULT_OK, new Intent().putExtra(EXTRA_REORDER, true));
            finish();
        });
        columns = config.columns;
        rowsBelowDock = config.rowsBelowDock;
        dockOpacity = config.dockOpacity;
        clockFormat = config.clockFormat;
        animations = config.animations;
        advancedEffects = config.animations && config.advancedEffects;

        int[] ids = {R.id.columns4, R.id.columns5, R.id.columns6, R.id.columns7};
        for (int i = 0; i < ids.length; i++) {
            final int value = i + 4;
            columnChoices[i] = findViewById(ids[i]);
            columnChoices[i].setOnClickListener(v -> {
                if (columns == value) return;
                columns = value;
                choices.edit().putInt("columns", value).apply();
                changed();
                refresh();
            });
        }
        int[] rowIds = {R.id.rows0, R.id.rows1, R.id.rows2, R.id.rows3};
        for (int i = 0; i < rowIds.length; i++) {
            final int value = i;
            rowChoices[i] = findViewById(rowIds[i]);
            rowChoices[i].setOnClickListener(v -> {
                if (rowsBelowDock == value) return;
                rowsBelowDock = value;
                choices.edit().putInt(Config.ROWS_BELOW_DOCK_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] dockIds = {R.id.dock100, R.id.dock70, R.id.dock50, R.id.dock30};
        for (int i = 0; i < dockIds.length; i++) {
            final int value = DOCK_OPACITIES[i];
            dockChoices[i] = findViewById(dockIds[i]);
            dockChoices[i].setOnClickListener(v -> {
                if (dockOpacity == value) return;
                dockOpacity = value;
                choices.edit().putInt(Config.DOCK_OPACITY_KEY, value).apply();
                changed();
                refresh();
            });
        }
        int[] clockIds = {R.id.clockSystem, R.id.clock12, R.id.clock24};
        for (int i = 0; i < clockIds.length; i++) {
            final String value = CLOCK_FORMATS[i];
            clockChoices[i] = findViewById(clockIds[i]);
            clockChoices[i].setOnClickListener(v -> {
                if (value.equals(clockFormat)) return;
                clockFormat = value;
                choices.edit().putString(Config.CLOCK_FORMAT_KEY, value).apply();
                changed();
                refresh();
            });
        }
        // Mirror text alignment without globally opting the launcher into RTL. Numeric rows
        // still need explicit ordering in Android's no-supportsRtl compatibility mode.
        if (getResources().getBoolean(R.bool.rtl_menu_bar))
            findViewById(android.R.id.content).setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if (getResources().getBoolean(R.bool.rtl_app_grid)) {
            reverseRow(columnChoices);
            reverseRow(rowChoices);
            reverseRow(dockChoices);
            reverseRow(clockChoices);
        }
        wallpaperChoice = findViewById(R.id.wallpaperChoice);
        wallpaperChoice.setOnClickListener(v -> showWallpaperPicker());
        animationsChoice = findViewById(R.id.animationsChoice);
        animationsChoice.setOnClickListener(v -> {
            animations = !animations;
            if (!animations) advancedEffects = false;
            choices.edit().putBoolean("animations", animations)
                    .putBoolean("advanced_effects", advancedEffects).apply();
            changed();
            refresh();
        });
        advancedChoice = findViewById(R.id.advancedChoice);
        advancedChoice.setOnClickListener(v -> {
            if (advancedEffects) {
                setAdvanced(false);
            } else {
                new AlertDialog.Builder(this)
                        .setTitle(R.string.advanced_effects)
                        .setMessage(R.string.advanced_effects_warning)
                        .setPositiveButton(R.string.enable, (dialog, which) -> setAdvanced(true))
                        .setNegativeButton(android.R.string.cancel, null)
                        .show();
            }
        });
        openOnStartChoice = findViewById(R.id.openOnStartChoice);
        if (config.openOnStartChoice) {
            openOnStartChoice.setVisibility(View.VISIBLE);
            openOnStartChoice.setOnClickListener(v -> showOpenOnStartPicker());
        }
        onlineWallpaperChoice = findViewById(R.id.onlineWallpaperChoice);
        onlineWallpaperChoice.setOnClickListener(v -> showOnlineWallpaperPicker());
        calendarChoice = findViewById(R.id.calendarChoice);
        calendarChoice.setOnClickListener(v -> {
            choices.edit().putBoolean(MonthCalendarView.KEY, !MonthCalendarView.enabled(this)).apply();
            changed();
            refresh();
        });
        screensaverChoice = findViewById(R.id.screensaverChoice);
        screensaverChoice.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS));
            } catch (ActivityNotFoundException | SecurityException e) {
                // Many TVs hide the screensaver page: say how to pick it from a computer.
                Toast.makeText(this, R.string.screensaver_hint, Toast.LENGTH_LONG).show();
            }
        });
        wallpaperQualityChoice = findViewById(R.id.wallpaperQualityChoice);
        wallpaperQualityChoice.setOnClickListener(v -> {
            choices.edit().putString(OnlineWallpaper.QUALITY_KEY,
                    OnlineWallpaper.is4k(this) ? OnlineWallpaper.FHD : OnlineWallpaper.UHD).apply();
            OnlineWallpaper.invalidate(this);   // a changed size fetches the picture again
            changed();
            refresh();
        });
        findViewById(R.id.wallpaperTvChoice).setOnClickListener(v -> pickFromTv());
        findViewById(R.id.wallpaperGalleryChoice).setOnClickListener(v -> startActivityForResult(
                new Intent(this, WallpaperGalleryActivity.class)
                        .putExtra(WallpaperGalleryActivity.EXTRA_MODE, WallpaperGalleryActivity.MODE_ONLINE), REQUEST_GALLERY));
        rotateChoice = findViewById(R.id.rotateChoice);
        rotateChoice.setOnClickListener(v -> {
            boolean on = !WallpaperLibrary.rotateOn(this);
            if (on && WallpaperLibrary.images(this).isEmpty()) {
                Toast.makeText(this, R.string.rotate_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            WallpaperLibrary.setRotate(this, on);
            changed();
            refresh();
        });
        findViewById(R.id.rotateIntervalChoice).setOnClickListener(v -> {
            choices.edit().putInt(WallpaperLibrary.INTERVAL_KEY,
                    WallpaperLibrary.nextInterval(WallpaperLibrary.interval(this))).apply();
            changed();
            refresh();
        });
        findViewById(R.id.rotateOrderChoice).setOnClickListener(v -> {
            boolean shuffle = WallpaperRotation.ORDER_SHUFFLE.equals(WallpaperLibrary.order(this));
            choices.edit().putString(WallpaperLibrary.ORDER_KEY,
                    shuffle ? WallpaperRotation.ORDER_SEQUENTIAL : WallpaperRotation.ORDER_SHUFFLE).apply();
            changed();
            refresh();
        });
        findViewById(R.id.rotateNowChoice).setOnClickListener(v -> {
            int count = WallpaperLibrary.images(this).size();
            if (!WallpaperLibrary.rotateOn(this) || count == 0) {
                Toast.makeText(this, R.string.rotate_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            if (count == 1) {
                Toast.makeText(this, R.string.rotate_one_photo, Toast.LENGTH_SHORT).show();
                return;
            }
            WallpaperLibrary.changeNow(this);
            changed();
            Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
        });
        findViewById(R.id.rotateAddChoice).setOnClickListener(v -> QrDialogs.libraryUpload(this, () -> {
            // Sending photos means wanting them as the wallpaper: switch "My wallpapers" on (and online off).
            WallpaperLibrary.setRotate(this, true);
            changed();
            refresh();
        }));
        findViewById(R.id.rotateClearChoice).setOnClickListener(v -> {
            int count = WallpaperLibrary.images(this).size();
            if (count == 0) return;
            new android.app.AlertDialog.Builder(this)
                    .setMessage(getString(R.string.rotate_clear_confirm, count))
                    .setPositiveButton(android.R.string.ok, (d, w) -> {
                        WallpaperLibrary.clear(this);
                        WallpaperLibrary.setRotate(this, false);
                        changed();
                        Toast.makeText(this, R.string.rotate_cleared, Toast.LENGTH_SHORT).show();
                        refresh();
                    })
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
        });
        findViewById(R.id.aboutChoice).setOnClickListener(v -> QrDialogs.about(this));
        updateChoice = findViewById(R.id.updateChoice);
        updateChoice.setOnClickListener(v -> checkForUpdate());
        styleChoice = findViewById(R.id.styleChoice);
        styleChoice.setOnClickListener(v -> showStylePicker());
        weatherChoice = findViewById(R.id.weatherChoice);
        weatherChoice.setOnClickListener(v -> {
            choices.edit().putBoolean(Weather.KEY, !Weather.enabled(this)).apply();
            changed();
            refresh();
        });
        weatherPlaceChoice = findViewById(R.id.weatherPlaceChoice);
        weatherPlaceChoice.setOnClickListener(v -> showWeatherPlaceDialog(""));
        nowPlayingChoice = findViewById(R.id.nowPlayingChoice);
        nowPlayingChoice.setOnClickListener(v -> {
            if (!NowPlaying.hasAccess(this)) {
                // The access is a system grant: take the owner to where it is given, or say how to give it.
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(this, R.string.np_access_hint, Toast.LENGTH_LONG).show();
                }
                return;
            }
            choices.edit().putBoolean(NowPlaying.KEY, !NowPlaying.enabled(this)).apply();
            changed();
            refresh();
        });
        followThemeChoice = findViewById(R.id.followThemeChoice);
        followThemeChoice.setOnClickListener(v -> {
            if (!hasOnTvChoices()) return;
            choices.edit().remove(UiStyle.KEY).remove(Weather.KEY).remove(Weather.PLACE_NAME_KEY).remove(Weather.PLACE_LAT_KEY)
                    .remove(Weather.PLACE_LON_KEY).remove(NowPlaying.KEY)
                    .remove(OnlineWallpaper.KEY).remove(OnlineWallpaper.QUALITY_KEY).remove(MonthCalendarView.KEY).remove("columns").remove(Config.ROWS_BELOW_DOCK_KEY).remove("animations")
                    .remove("advanced_effects").remove(Config.WALLPAPER_CHOICE_KEY)
                    .remove(Config.DOCK_OPACITY_KEY).remove(Config.CLOCK_FORMAT_KEY).remove(OpenOnStart.KEY).commit();
            Config current = Config.load(this);
            columns = current.columns;
            rowsBelowDock = current.rowsBelowDock;
            dockOpacity = current.dockOpacity;
            clockFormat = current.clockFormat;
            animations = current.animations;
            advancedEffects = current.animations && current.advancedEffects;
            changed();
            refresh();
        });
        findViewById(R.id.defaultHomeChoice).setOnClickListener(v ->
                open(new Intent(this, HomeSettingsActivity.class)));
        findViewById(R.id.tvSettingsChoice).setOnClickListener(v ->
                open(SystemSettings.intent(this, Settings.ACTION_SETTINGS)));
        refresh();
        groups[openGroup][0].requestFocus();
    }

    private final View[][] groups = new View[5][];
    private int openGroup = 0;

    /** Folds the settings into groups: a header opens its group and closes the others. */
    private void setUpGroups() {
        int[] headers = {R.id.hdrAppearance, R.id.hdrWallpaper, R.id.hdrWidgets, R.id.hdrSystem, R.id.hdrApp};
        int[] bodies = {R.id.grpAppearance, R.id.grpWallpaper, R.id.grpWidgets, R.id.grpSystem, R.id.grpApp};
        for (int i = 0; i < headers.length; i++) {
            final int index = i;
            groups[i] = new View[]{findViewById(headers[i]), findViewById(bodies[i])};
            groups[i][0].setOnClickListener(v -> {
                openGroup = openGroup == index ? -1 : index;
                syncGroups();
                // Bring the header to the top, so the group's rows follow it on screen.
                final View header = v;
                header.post(() -> {
                    android.widget.ScrollView sv = (android.widget.ScrollView) findViewById(R.id.settingsCard)
                            .findViewById(R.id.settingsScroll);
                    if (sv != null) sv.smoothScrollTo(0, Math.max(0, header.getTop() - Math.round(
                            48 * getResources().getDisplayMetrics().density)));
                });
            });
        }
        syncGroups();
    }

    private void syncGroups() {
        for (int i = 0; i < groups.length; i++) {
            boolean open = i == openGroup;
            groups[i][1].setVisibility(open ? View.VISIBLE : View.GONE);
            TextView h = (TextView) groups[i][0];
            CharSequence t = h.getText().toString();
            if (t.length() > 2 && (t.charAt(0) == '\u25B8' || t.charAt(0) == '\u25BE')) t = t.subSequence(2, t.length());
            h.setText((open ? "\u25BE " : "\u25B8 ") + t);
        }
    }

    private static final int REQUEST_PICK_IMAGE = 71, REQUEST_GALLERY = 72;

    private void pickFromTv() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
        try {
            startActivityForResult(pick, REQUEST_PICK_IMAGE);
        } catch (ActivityNotFoundException | SecurityException e) {
            // No file picker on this TV: list its pictures in the launcher instead.
            startActivityForResult(new Intent(this, WallpaperGalleryActivity.class)
                    .putExtra(WallpaperGalleryActivity.EXTRA_MODE, WallpaperGalleryActivity.MODE_DEVICE), REQUEST_GALLERY);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_IMAGE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            final android.net.Uri uri = data.getData();
            Toast.makeText(this, R.string.gallery_working, Toast.LENGTH_SHORT).show();
            Thread t = new Thread(() -> {
                boolean ok;
                try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                    ok = in != null && OnlineWallpaper.importStream(getApplicationContext(), in);
                } catch (java.io.IOException | RuntimeException e) {
                    ok = false;
                }
                final boolean done = ok;
                handler.post(() -> {
                    if (isDestroyed()) return;
                    if (done) wallpaperPicked();
                    else Toast.makeText(this, R.string.gallery_failed, Toast.LENGTH_LONG).show();
                });
            }, "tvhome-import");
            t.setDaemon(true);
            t.start();
        } else if (requestCode == REQUEST_GALLERY && resultCode == RESULT_OK) {
            wallpaperPicked();
        }
    }

    /** A picture of the owner's own is now the wallpaper (it was saved and switched on by OnlineWallpaper.useCustom). */
    private void wallpaperPicked() {
        changed();
        Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();   // back from the system's notification access page, say
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private String wallpaperLabel(String id) {
        switch (id) {
            case OnlineWallpaper.BING: return getString(R.string.wallpaper_source_bing);
            case OnlineWallpaper.WIKIMEDIA: return getString(R.string.wallpaper_source_wikimedia);
            case OnlineWallpaper.PICSUM: return getString(R.string.wallpaper_source_picsum);
            case OnlineWallpaper.CUSTOM: return getString(R.string.wallpaper_source_custom);
            default: return getString(R.string.wallpaper_source_off);
        }
    }

    private void showOnlineWallpaperPicker() {
        String[] labels = new String[OnlineWallpaper.ALL.length];
        for (int i = 0; i < labels.length; i++) labels[i] = wallpaperLabel(OnlineWallpaper.ALL[i]);
        int checked = java.util.Arrays.asList(OnlineWallpaper.ALL).indexOf(OnlineWallpaper.chosen(this));
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_source_label)
                .setSingleChoiceItems(labels, Math.max(0, checked), (dialog, which) -> {
                    dialog.dismiss();
                    SharedPreferences.Editor pick = choices.edit().putString(OnlineWallpaper.KEY, OnlineWallpaper.ALL[which]);
                    // An online source and "My wallpapers" exclude each other.
                    if (!OnlineWallpaper.OFF.equals(OnlineWallpaper.ALL[which])) pick.putBoolean(WallpaperLibrary.ROTATE_KEY, false);
                    pick.apply();
                    OnlineWallpaper.invalidate(this);   // choosing a source (again) fetches a new picture
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    // ---- update from GitHub --------------------------------------------------------------------------

    private void checkForUpdate() {
        if (busyUpdating) return;
        if (Updater.repo(this).isEmpty()) {
            Toast.makeText(this, R.string.update_no_repo, Toast.LENGTH_LONG).show();
            return;
        }
        busyUpdating = true;
        updateChoice.setText(R.string.update_checking);
        Updater.check(this, handler, (release, failed) -> {
            busyUpdating = false;
            if (isDestroyed()) return;
            refresh();
            if (failed) {
                Toast.makeText(this, R.string.update_failed, Toast.LENGTH_LONG).show();
            } else if (release == null || !Updater.isNewer(release.version, Updater.currentVersion(this))) {
                Toast.makeText(this, getString(R.string.update_latest, Updater.currentVersion(this)), Toast.LENGTH_LONG).show();
            } else {
                showUpdateDialog(release);
            }
        });
    }

    private void showUpdateDialog(Updater.Release release) {
        String notes = release.notes == null ? "" : release.notes.trim();
        if (notes.length() > 600) notes = notes.substring(0, 600) + "…";
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.update_available_title, release.version))
                .setMessage(getString(R.string.update_available_body, Updater.currentVersion(this), notes))
                .setPositiveButton(R.string.update_download, (d, w) -> startUpdate(release))
                .setNegativeButton(R.string.update_later, null)
                .show();
    }

    private void startUpdate(Updater.Release release) {
        if (!Updater.canInstall(this)) {
            // Android's "install unknown apps" switch for this app: send the owner to it, once.
            Toast.makeText(this, R.string.update_unknown_sources, Toast.LENGTH_LONG).show();
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (ActivityNotFoundException | SecurityException e) {
                Toast.makeText(this, R.string.update_install_failed, Toast.LENGTH_LONG).show();
            }
            return;
        }
        busyUpdating = true;
        updateChoice.setText(getString(R.string.update_downloading, 0));
        Updater.download(this, release, handler, new Updater.DownloadCallback() {
            @Override
            public void onProgress(int percent) {
                if (!isDestroyed()) updateChoice.setText(getString(R.string.update_downloading, percent));
            }

            @Override
            public void onDownloaded(File apk) {
                busyUpdating = false;
                if (isDestroyed()) return;
                refresh();
                try {
                    Updater.install(LauncherSettingsActivity.this, apk);
                } catch (java.io.IOException | RuntimeException e) {
                    Toast.makeText(LauncherSettingsActivity.this, R.string.update_install_failed, Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailed() {
                busyUpdating = false;
                if (isDestroyed()) return;
                refresh();
                Toast.makeText(LauncherSettingsActivity.this, R.string.update_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showStylePicker() {
        String[] labels = {getString(R.string.ui_style_default), getString(R.string.ui_style_liquid_glass),
                getString(R.string.ui_style_xperia)};
        int checked = java.util.Arrays.asList(UiStyle.ALL).indexOf(UiStyle.chosen(this));
        new AlertDialog.Builder(this)
                .setTitle(R.string.ui_style_label)
                .setSingleChoiceItems(labels, Math.max(0, checked), (dialog, which) -> {
                    dialog.dismiss();
                    choices.edit().putString(UiStyle.KEY, UiStyle.ALL[which]).apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private String styleLabel() {
        switch (UiStyle.chosen(this)) {
            case UiStyle.LIQUID_GLASS: return getString(R.string.ui_style_liquid_glass);
            case UiStyle.XPERIA: return getString(R.string.ui_style_xperia);
            default: return getString(R.string.ui_style_default);
        }
    }

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
    }

    private void showWallpaperPicker() {
        File dir = Config.dir(this);
        List<File> images = new java.util.ArrayList<>(WallpaperRotation.images(
                dir == null ? null : new File(dir, "wallpapers")));
        // A theme with a single wallpaper.jpg offers that picture too (Config maps the choice back to it).
        File single = dir == null ? null : new File(dir, Config.WALLPAPER_NAME);
        if (single != null && single.isFile()) images.add(0, single);
        String[] labels = new String[images.size() + 1];
        for (int i = 0; i < images.size(); i++) labels[i] = images.get(i).getName();
        labels[images.size()] = getString(R.string.wallpaper_none);
        String current = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        int checked = "none".equals(current) ? images.size()
                : indexOf(images, current);
        new AlertDialog.Builder(this)
                .setTitle(R.string.wallpaper_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == images.size()) {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY, "none").apply();
                    } else {
                        choices.edit().putString(Config.WALLPAPER_CHOICE_KEY,
                                images.get(which).getName()).apply();
                    }
                    changed();
                    Toast.makeText(this, R.string.wallpaper_applied, Toast.LENGTH_SHORT).show();
                    refresh();
                })
                .setNeutralButton(R.string.wallpaper_theme_default, (dialog, which) -> {
                    choices.edit().remove(Config.WALLPAPER_CHOICE_KEY).apply();
                    changed();
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** Off, then every app with a TV entry point by name. Saved at once; it is read on the next boot. */
    private void showOpenOnStartPicker() {
        PackageManager pm = getPackageManager();
        List<String[]> apps = new ArrayList<>();
        Intent tv = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(tv, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName())) continue;
            boolean seen = false;
            for (String[] a : apps) seen |= a[1].equals(pkg);
            if (!seen) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, (a, b) -> a[0].compareToIgnoreCase(b[0]));
        String[] labels = new String[apps.size() + 1];
        labels[0] = getString(R.string.off);
        String current = choices.getString(OpenOnStart.KEY, "");
        int checked = 0;
        for (int i = 0; i < apps.size(); i++) {
            labels[i + 1] = apps.get(i)[0];
            if (apps.get(i)[1].equals(current)) checked = i + 1;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.open_on_start_label)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    dialog.dismiss();
                    if (which == 0) choices.edit().remove(OpenOnStart.KEY).apply();
                    else {
                        OpenOnStart.skipThisBoot(this);
                        choices.edit().putString(OpenOnStart.KEY, apps.get(which - 1)[1]).apply();
                    }
                    refresh();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** The picked app's name, its package when it is gone, or Off. */
    private String openOnStartLabel() {
        String pkg = choices.getString(OpenOnStart.KEY, "");
        if (pkg.isEmpty()) return getString(R.string.off);
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    private static int indexOf(List<File> images, String name) {
        if (name == null) return -1;
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).getName().equals(name)) return i;
        }
        return -1;
    }

    /**
     * Asks for a place name for the weather. The name is looked up (Open-Meteo's geocoder) and the owner picks
     * the right match, so the weather no longer follows the internet provider's city on a TV with no location.
     */
    private void showWeatherPlaceDialog(String typed) {
        float density = getResources().getDisplayMetrics().density;
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setHint(R.string.weather_place_example);
        input.setText(typed);
        input.setSelection(input.length());
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(R.string.weather_place_title)
                .setMessage(R.string.weather_place_message)
                .setPositiveButton(R.string.weather_place_search,
                        (dialog, which) -> searchWeatherPlace(input.getText().toString().trim()))
                .setNegativeButton(android.R.string.cancel, null);
        if (Weather.hasPicked(this)) {
            builder.setNeutralButton(R.string.weather_place_auto_button, (dialog, which) -> {
                choices.edit().remove(Weather.PLACE_NAME_KEY).remove(Weather.PLACE_LAT_KEY)
                        .remove(Weather.PLACE_LON_KEY).apply();
                changed();
                refresh();
                Toast.makeText(this, R.string.weather_place_reset, Toast.LENGTH_SHORT).show();
            });
        }
        AlertDialog dialog = builder.create();
        int pad = Math.round(24 * density);
        dialog.setView(input, pad, Math.round(8 * density), pad, 0);
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH) return false;
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        dialog.show();
    }

    private void searchWeatherPlace(String query) {
        if (query.isEmpty()) {
            Toast.makeText(this, R.string.weather_place_empty, Toast.LENGTH_SHORT).show();
            showWeatherPlaceDialog("");
            return;
        }
        Toast.makeText(this, R.string.weather_place_searching, Toast.LENGTH_SHORT).show();
        final String language = java.util.Locale.getDefault().getLanguage();
        Thread t = new Thread(() -> {
            List<WeatherFeed.Place> found = null;
            try {
                found = WeatherFeed.search(query, language);
            } catch (Exception e) {
                // Offline, or the service is down: said below.
            }
            final List<WeatherFeed.Place> result = found;
            handler.post(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (result == null) {
                    Toast.makeText(this, R.string.weather_place_failed, Toast.LENGTH_LONG).show();
                    showWeatherPlaceDialog(query);
                } else if (result.isEmpty()) {
                    Toast.makeText(this, R.string.weather_place_not_found, Toast.LENGTH_LONG).show();
                    showWeatherPlaceDialog(query);
                } else if (result.size() == 1) {
                    saveWeatherPlace(result.get(0));
                } else {
                    String[] labels = new String[result.size()];
                    for (int i = 0; i < labels.length; i++) labels[i] = result.get(i).label();
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.weather_place_pick)
                            .setItems(labels, (dialog, which) -> saveWeatherPlace(result.get(which)))
                            .setNegativeButton(android.R.string.cancel, null)
                            .show();
                }
            });
        }, "tvhome-geocode");
        t.setDaemon(true);
        t.start();
    }

    private void saveWeatherPlace(WeatherFeed.Place place) {
        // Picking a place means the owner wants the weather, so it is switched on too.
        choices.edit().putBoolean(Weather.KEY, true)
                .putString(Weather.PLACE_NAME_KEY, place.name.isEmpty() ? place.label() : place.name)
                .putString(Weather.PLACE_LAT_KEY, Double.toString(place.latitude))
                .putString(Weather.PLACE_LON_KEY, Double.toString(place.longitude)).apply();
        changed();
        refresh();
        Toast.makeText(this, getString(R.string.weather_place_saved, place.label()), Toast.LENGTH_LONG).show();
    }

    /**
     * A choice was saved. Home rebuilds when it next resumes because the change count moved, whether these
     * settings are left with Back or with the remote's Home button (which cancels the activity result).
     */
    private void changed() {
        setResult(RESULT_OK);
        choices.edit().putLong(Config.SETTINGS_REVISION_KEY,
                choices.getLong(Config.SETTINGS_REVISION_KEY, 0) + 1).apply();
    }

    private void setAdvanced(boolean enabled) {
        advancedEffects = enabled;
        choices.edit().putBoolean("advanced_effects", enabled).apply();
        changed();
        refresh();
    }

    private void refresh() {
        for (int i = 0; i < columnChoices.length; i++) {
            columnChoices[i].setSelected(columns == i + 4);
        }
        for (int i = 0; i < rowChoices.length; i++) {
            rowChoices[i].setSelected(rowsBelowDock == i);
        }
        for (int i = 0; i < dockChoices.length; i++) {
            dockChoices[i].setSelected(dockOpacity == DOCK_OPACITIES[i]);
        }
        for (int i = 0; i < clockChoices.length; i++) {
            clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
        }
        animationsChoice.setText(getString(R.string.animations_state,
                getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(getString(R.string.advanced_effects_state,
                getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        String wallpaperCurrent = choices.getString(Config.WALLPAPER_CHOICE_KEY, null);
        wallpaperChoice.setText(getString(R.string.wallpaper_state,
                "none".equals(wallpaperCurrent) ? getString(R.string.wallpaper_none)
                        : wallpaperCurrent != null ? wallpaperCurrent
                        : getString(R.string.wallpaper_theme_default)));
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        styleChoice.setText(getString(R.string.ui_style_state, styleLabel()));
        weatherChoice.setText(getString(R.string.weather_state,
                getString(Weather.enabled(this) ? R.string.on : R.string.off)));
        weatherPlaceChoice.setText(getString(R.string.weather_place_state, Weather.hasPicked(this)
                ? Weather.pickedName(this) : getString(R.string.weather_place_automatic)));
        nowPlayingChoice.setText(getString(R.string.np_access_state, getString(!NowPlaying.hasAccess(this)
                ? R.string.np_access_off : NowPlaying.enabled(this) ? R.string.on : R.string.off)));
        onlineWallpaperChoice.setText(getString(R.string.wallpaper_source_state, wallpaperLabel(OnlineWallpaper.chosen(this))));
        wallpaperQualityChoice.setText(getString(R.string.wallpaper_quality_state,
                getString(OnlineWallpaper.is4k(this) ? R.string.quality_4k : R.string.quality_fhd)));
        ((TextView) findViewById(R.id.wallpaperTvChoice)).setText(R.string.wallpaper_tv_row);
        ((TextView) findViewById(R.id.wallpaperGalleryChoice)).setText(R.string.wallpaper_gallery_row);
        int libraryCount = WallpaperLibrary.images(this).size();
        boolean rotating = WallpaperLibrary.rotateOn(this) && libraryCount > 0;
        rotateChoice.setText(getString(R.string.rotate_state, getString(rotating ? R.string.on : R.string.off)));
        ((TextView) findViewById(R.id.rotateIntervalChoice)).setText(
                getString(R.string.rotate_interval_state, WallpaperLibrary.interval(this)));
        ((TextView) findViewById(R.id.rotateOrderChoice)).setText(getString(R.string.rotate_order_state,
                getString(WallpaperRotation.ORDER_SEQUENTIAL.equals(WallpaperLibrary.order(this))
                        ? R.string.rotate_order_sequential : R.string.rotate_order_random)));
        ((TextView) findViewById(R.id.rotateNowChoice)).setText(R.string.rotate_now);
        ((TextView) findViewById(R.id.rotateAddChoice)).setText(R.string.rotate_add);
        ((TextView) findViewById(R.id.rotateClearChoice)).setText(getString(R.string.rotate_clear, libraryCount));
        for (int id : new int[]{R.id.rotateIntervalChoice, R.id.rotateOrderChoice, R.id.rotateNowChoice}) {
            findViewById(id).setAlpha(rotating ? 1f : 0.5f);
        }
        findViewById(R.id.rotateClearChoice).setAlpha(libraryCount > 0 ? 1f : 0.5f);
        ((TextView) findViewById(R.id.aboutChoice)).setText(R.string.about_row);
        calendarChoice.setText(getString(R.string.calendar_state,
                getString(MonthCalendarView.enabled(this) ? R.string.on : R.string.off)));
        screensaverChoice.setText(R.string.screensaver_state);
        if (!busyUpdating) updateChoice.setText(getString(R.string.update_check, Updater.currentVersion(this)));
        followThemeChoice.setSelected(!hasOnTvChoices());
    }

    private boolean hasOnTvChoices() {
        return choices.contains(OnlineWallpaper.KEY) || choices.contains(WallpaperLibrary.ROTATE_KEY) || choices.contains(WallpaperLibrary.INTERVAL_KEY) || choices.contains(WallpaperLibrary.ORDER_KEY) || choices.contains(OnlineWallpaper.QUALITY_KEY) || choices.contains(MonthCalendarView.KEY)
                || choices.contains(UiStyle.KEY) || choices.contains(Weather.KEY) || choices.contains(Weather.PLACE_LAT_KEY) || choices.contains(NowPlaying.KEY)
                || choices.contains("columns") || choices.contains(Config.ROWS_BELOW_DOCK_KEY)
                || choices.contains("animations") || choices.contains("advanced_effects")
                || choices.contains(Config.WALLPAPER_CHOICE_KEY) || choices.contains(Config.DOCK_OPACITY_KEY)
                || choices.contains(Config.CLOCK_FORMAT_KEY) || choices.contains(OpenOnStart.KEY);
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
