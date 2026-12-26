package com.gathin.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.widget.ScrollView;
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
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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

    static final String EXTRA_REORDER = "com.gathin.tvhome.extra.REORDER_FROM_SETTINGS";
    private SharedPreferences choices;
    private final TextView[] columnChoices = new TextView[4];
    private static final int[] DOCK_OPACITIES = {100, 70, 50, 30};
    private final TextView[] dockChoices = new TextView[DOCK_OPACITIES.length];
    private static final String[] CLOCK_FORMATS = {"system", "12", "24"};
    private final TextView[] clockChoices = new TextView[CLOCK_FORMATS.length];
    private TextView animationsChoice;
    private TextView overlayChoice;
    private TextView advancedChoice;
    private TextView openOnStartChoice;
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
        card.setBackground(new LiquidGlassDrawable(22 * density, density));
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
            reverseRow(dockChoices);
            reverseRow(clockChoices);
        }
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
                Glass.builder(this)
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
        findViewById(R.id.styleChoice).setOnClickListener(v -> showStylePicker());
        findViewById(R.id.dockDimChoice).setOnClickListener(v -> {
            choices.edit().putInt(InterfaceStyle.DIM_KEY,
                    ScreenMargins.next(InterfaceStyle.DIM_SECONDS, InterfaceStyle.dimSeconds(this))).apply();
            changed();
            refresh();
        });
        overlayChoice = findViewById(R.id.overlayChoice);
        overlayChoice.setOnClickListener(v -> {
            choices.edit().putBoolean(UiStyle.OVERLAY_KEY, !UiStyle.overlayEffects(this)).apply();
            changed();
            refresh();
        });
        bindMargin(R.id.marginTopChoice, ScreenMargins.TOP_KEY, ScreenMargins.TOP, ScreenMargins.TOP_DEFAULT);
        bindMargin(R.id.marginSideChoice, ScreenMargins.SIDE_KEY, ScreenMargins.SIDE, ScreenMargins.SIDE_DEFAULT);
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
                // Many TVs hide the screensaver page (older Sony Bravia). With WRITE_SECURE_SETTINGS, granted once over
                // adb, the launcher picks its own screensaver; without it, say how to do it from a computer.
                if (selectOwnScreensaver()) Toast.makeText(this, R.string.screensaver_set, Toast.LENGTH_LONG).show();
                else Toast.makeText(this, R.string.screensaver_hint, Toast.LENGTH_LONG).show();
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
        findViewById(R.id.rotateManageChoice).setOnClickListener(v -> {
            if (WallpaperLibrary.images(this).isEmpty()) {
                Toast.makeText(this, R.string.rotate_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            startActivityForResult(new Intent(this, WallpaperGalleryActivity.class)
                    .putExtra(WallpaperGalleryActivity.EXTRA_MODE, WallpaperGalleryActivity.MODE_LIBRARY), REQUEST_GALLERY);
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
            Glass.builder(this)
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
        weatherChoice = findViewById(R.id.weatherChoice);
        weatherChoice.setOnClickListener(v -> {
            choices.edit().putBoolean(Weather.KEY, !Weather.enabled(this)).apply();
            changed();
            refresh();
        });
        weatherPlaceChoice = findViewById(R.id.weatherPlaceChoice);
        weatherPlaceChoice.setOnClickListener(v -> showWeatherPlaceDialog(""));
        findViewById(R.id.weatherRefreshChoice).setOnClickListener(v -> {
            choices.edit().putInt(Weather.REFRESH_KEY,
                    ScreenMargins.next(Weather.REFRESH_MINUTES, Weather.refreshMinutes(this))).apply();
            changed();
            refresh();
        });
        nowPlayingChoice = findViewById(R.id.nowPlayingChoice);
        nowPlayingChoice.setOnClickListener(v -> {
            if (!NowPlaying.hasAccess(this)) {
                // The access is a system grant: take the owner to where it is given, or say how to give it.
                if (NowPlaying.grantAccess(this)) {
                    // This launcher could give itself the access: switch it on straight away.
                    choices.edit().putBoolean(NowPlaying.KEY, true).apply();
                    changed();
                    refresh();
                    return;
                }
                if (!openNotificationAccess()) Toast.makeText(this, R.string.np_access_hint, Toast.LENGTH_LONG).show();
                return;
            }
            choices.edit().putBoolean(NowPlaying.KEY, !NowPlaying.enabled(this)).apply();
            changed();
            refresh();
        });
        findViewById(R.id.parentalChoice).setOnClickListener(v ->
                open(new Intent(this, ParentalActivity.class)));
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
                            4 * getResources().getDisplayMetrics().density)));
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

    private static final int REQUEST_GALLERY = 72;

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_GALLERY && resultCode == RESULT_OK) wallpaperPicked();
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

    /** Makes GrapeDream the system screensaver (and switches screensavers on); false without WRITE_SECURE_SETTINGS. */
    private boolean selectOwnScreensaver() {
        if (checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) return false;
        try {
            android.content.ContentResolver cr = getContentResolver();
            String dream = new android.content.ComponentName(this, GrapeDream.class).flattenToString();
            return Settings.Secure.putString(cr, "screensaver_components", dream)
                    && Settings.Secure.putInt(cr, "screensaver_enabled", 1);
        } catch (SecurityException e) {
            return false;
        }
    }

    /**
     * Opens the system's notification-access screen. Some TV firmware (older Sony Bravia, for one) hides the standard
     * action, so the settings app's own screens are tried by name too; true when one of them opened.
     */
    private boolean openNotificationAccess() {
        Intent[] tries = {
                new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
                new Intent().setComponent(new android.content.ComponentName("com.android.settings",
                        "com.android.settings.Settings$NotificationAccessSettingsActivity")),
                new Intent().setComponent(new android.content.ComponentName("com.android.settings",
                        "com.android.settings.Settings$NotificationListenerSettingsActivity")),
                new Intent().setComponent(new android.content.ComponentName("com.android.settings",
                        "com.android.settings.SubSettings"))
                        .putExtra(":settings:show_fragment", "com.android.settings.notification.NotificationAccessSettings"),
        };
        for (Intent intent : tries) {
            try {
                startActivity(intent);
                return true;
            } catch (ActivityNotFoundException | SecurityException e) {
                // Not on this firmware: try the next.
            }
        }
        return false;
    }

    private void showOnlineWallpaperPicker() {
        String[] labels = new String[OnlineWallpaper.ALL.length];
        for (int i = 0; i < labels.length; i++) labels[i] = wallpaperLabel(OnlineWallpaper.ALL[i]);
        int checked = java.util.Arrays.asList(OnlineWallpaper.ALL).indexOf(OnlineWallpaper.chosen(this));
        Glass.builder(this)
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
        // The notes are Markdown: keep the first language's part, drop the markup, and cap the length.
        int english = notes.indexOf("\n---");
        if (english > 0) notes = notes.substring(0, english);
        notes = notes.replaceAll("(?m)^#+\\s*", "").replace("**", "").replace("`", "").trim();
        if (notes.length() > 500) notes = notes.substring(0, 500) + "…";
        float d = getResources().getDisplayMetrics().density;
        TextView body = new TextView(this);
        body.setText(getString(R.string.update_available_body, Updater.currentVersion(this), notes));
        body.setTextColor(Color.WHITE);
        body.setTextSize(16);
        body.setLineSpacing(0f, 1.15f);
        body.setPadding(Math.round(24 * d), Math.round(8 * d), Math.round(24 * d), Math.round(8 * d));
        // The text scrolls inside a box of limited height, so the two buttons below it always fit on the screen.
        ScrollView scroll = new ScrollView(this) {
            @Override
            protected void onMeasure(int w, int h) {
                int max = Math.round(getResources().getDisplayMetrics().heightPixels * 0.42f);
                super.onMeasure(w, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(body);
        scroll.setFocusable(true);   // the remote can scroll long notes with Up/Down
        Glass.builder(this)
                .setTitle(getString(R.string.update_available_title, release.version))
                .setView(scroll)
                .setPositiveButton(R.string.update_download, (d1, w) -> startUpdate(release))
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

    private void reverseRow(TextView[] views) {
        LinearLayout row = (LinearLayout) views[0].getParent();
        row.removeAllViews();
        for (int i = views.length - 1; i >= 0; i--) row.addView(views[i]);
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
        Glass.builder(this)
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
        AlertDialog.Builder builder = Glass.builder(this)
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
                    Glass.builder(this)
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
    /** Two layouts, each with a little picture: Current and Fixed Bottom Dock. Press one to switch to it. */
    private void showStylePicker() {
        final float d = getResources().getDisplayMetrics().density;
        final String now = InterfaceStyle.chosen(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Math.round(20 * d), Math.round(6 * d), Math.round(20 * d), Math.round(6 * d));
        final AlertDialog[] dialog = new AlertDialog[1];
        String[] ids = {InterfaceStyle.CURRENT, InterfaceStyle.BOTTOM_DOCK};
        int[] names = {R.string.style_current, R.string.style_bottom_dock};
        int[] details = {R.string.style_current_desc, R.string.style_bottom_dock_desc};
        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setFocusable(true);
            row.setClickable(true);
            row.setBackground(UiStyle.pill(null, d));
            row.setActivated(id.equals(now));
            row.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
            StylePreview preview = new StylePreview(this, InterfaceStyle.BOTTOM_DOCK.equals(id));
            row.addView(preview, new LinearLayout.LayoutParams(Math.round(128 * d), Math.round(72 * d)));
            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.setPadding(Math.round(16 * d), 0, 0, 0);
            TextView title = new TextView(this);
            title.setText((id.equals(now) ? "✓  " : "") + getString(names[i]));
            title.setTextColor(Color.WHITE);
            title.setTextSize(18);
            TextView sub = new TextView(this);
            sub.setText(details[i]);
            sub.setTextColor(0xCCFFFFFF);
            sub.setTextSize(13);
            text.addView(title);
            text.addView(sub);
            row.addView(text, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Math.round(8 * d);
            row.setOnClickListener(v -> {
                if (!id.equals(InterfaceStyle.chosen(this))) {
                    choices.edit().putString(InterfaceStyle.KEY, id).apply();
                    changed();
                    refresh();
                }
                dialog[0].dismiss();
            });
            list.addView(row, lp);
        }
        dialog[0] = Glass.builder(this)
                .setTitle(R.string.style_title)
                .setView(list)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        dialog[0].show();
    }

    /** A row that steps through the listed distances (dp) each time it is pressed. */
    private void bindMargin(int id, String key, int[] options, int def) {
        findViewById(id).setOnClickListener(v -> {
            int now = choices.getInt(key, def);
            choices.edit().putInt(key, ScreenMargins.next(options, now)).apply();
            changed();
            refresh();
        });
    }

    private void marginText(int id, int label, String key, int def) {
        int value = choices.getInt(key, def);
        ((TextView) findViewById(id)).setText(getString(label, value));
    }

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
        for (int i = 0; i < dockChoices.length; i++) {
            dockChoices[i].setSelected(dockOpacity == DOCK_OPACITIES[i]);
        }
        for (int i = 0; i < clockChoices.length; i++) {
            clockChoices[i].setSelected(CLOCK_FORMATS[i].equals(clockFormat));
        }
        marginText(R.id.marginTopChoice, R.string.margin_top_state, ScreenMargins.TOP_KEY, ScreenMargins.TOP_DEFAULT);
        marginText(R.id.marginSideChoice, R.string.margin_side_state, ScreenMargins.SIDE_KEY, ScreenMargins.SIDE_DEFAULT);
        ((TextView) findViewById(R.id.styleChoice)).setText(getString(R.string.style_state,
                getString(InterfaceStyle.bottomDock(this) ? R.string.style_bottom_dock : R.string.style_current)));
        TextView dimRow = findViewById(R.id.dockDimChoice);
        int dim = InterfaceStyle.dimSeconds(this);
        dimRow.setText(getString(R.string.dock_dim_state, dim == 0 ? getString(R.string.off) : getString(R.string.dock_dim_seconds, dim)));
        dimRow.setVisibility(InterfaceStyle.bottomDock(this) ? View.VISIBLE : View.GONE);
        overlayChoice.setText(getString(R.string.overlay_state,
                getString(UiStyle.overlayEffects(this) ? R.string.on : R.string.off)));
        animationsChoice.setText(getString(R.string.animations_state,
                getString(animations ? R.string.on : R.string.off)));
        advancedChoice.setText(getString(R.string.advanced_effects_state,
                getString(advancedEffects ? R.string.on : R.string.off)));
        advancedChoice.setEnabled(animations);
        advancedChoice.setAlpha(animations ? 1f : 0.5f);
        openOnStartChoice.setText(getString(R.string.open_on_start_state, openOnStartLabel()));
        weatherChoice.setText(getString(R.string.weather_state,
                getString(Weather.enabled(this) ? R.string.on : R.string.off)));
        weatherPlaceChoice.setText(getString(R.string.weather_place_state, Weather.hasPicked(this)
                ? Weather.pickedName(this) : getString(R.string.weather_place_automatic)));
        ((TextView) findViewById(R.id.weatherRefreshChoice)).setText(getString(R.string.weather_refresh_state,
                Weather.refreshMinutes(this) >= 60 ? getString(R.string.weather_refresh_hour)
                        : getString(R.string.weather_refresh_minutes, Weather.refreshMinutes(this))));
        nowPlayingChoice.setText(getString(R.string.np_access_state, getString(!NowPlaying.hasAccess(this)
                ? R.string.np_access_off : NowPlaying.enabled(this) ? R.string.on : R.string.off)));
        onlineWallpaperChoice.setText(getString(R.string.wallpaper_source_state, wallpaperLabel(OnlineWallpaper.chosen(this))));
        wallpaperQualityChoice.setText(getString(R.string.wallpaper_quality_state,
                getString(OnlineWallpaper.is4k(this) ? R.string.quality_4k : R.string.quality_fhd)));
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
        ((TextView) findViewById(R.id.rotateManageChoice)).setText(getString(R.string.rotate_manage, libraryCount));
        findViewById(R.id.rotateManageChoice).setAlpha(libraryCount > 0 ? 1f : 0.5f);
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
    }

    private void open(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_LONG).show();
        }
    }
}
