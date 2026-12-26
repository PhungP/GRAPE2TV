package com.gathin.tvhome;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** The parent's settings, behind the PIN (chosen here the first time). */
public class ParentalActivity extends Activity {
    private static final int[] DAILY_MIN = {15, 30, 45, 60, 90, 120, 180, 240, 0};

    private ParentalStore store;
    private PinPad pad;
    private TextView prompt;
    private String newPin;
    private boolean choosingPin;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new ParentalStore(this);
        setContentView(R.layout.activity_parental);
        prompt = findViewById(R.id.parentalPrompt);
        pad = new PinPad(this);
        ((LinearLayout) findViewById(R.id.parentalPad)).addView(pad);
        pad.setListener(this::onPin);
        askPin(!store.hasPin());
    }

    private void askPin(boolean choose) {
        choosingPin = choose;
        newPin = null;
        findViewById(R.id.parentalRows).setVisibility(View.GONE);
        findViewById(R.id.parentalPad).setVisibility(View.VISIBLE);
        prompt.setVisibility(View.VISIBLE);
        prompt.setText(choose ? R.string.parental_new_pin : R.string.parental_enter_pin);
        pad.focusFirst();
    }

    private void onPin(String pin) {
        if (!choosingPin) {
            if (store.checkPin(pin)) showRows();
            else prompt.setText(store.waitSec() > 0 ? getString(R.string.parental_pin_wait, store.waitSec())
                    : getString(R.string.parental_pin_wrong));
        } else if (newPin == null) {
            newPin = pin;
            prompt.setText(R.string.parental_pin_again);
        } else if (newPin.equals(pin)) {
            store.setPin(pin);
            showRows();
        } else {
            newPin = null;
            prompt.setText(R.string.parental_pin_mismatch);
        }
    }

    private void showRows() {
        findViewById(R.id.parentalPad).setVisibility(View.GONE);
        prompt.setVisibility(View.GONE);
        findViewById(R.id.parentalRows).setVisibility(View.VISIBLE);
        if (store.apps().isEmpty()) preselectYouTube();
        row(R.id.parentalOn).setOnClickListener(v -> toggle());
        row(R.id.parentalDaily).setOnClickListener(v -> pickDaily());
        row(R.id.parentalFrom).setOnClickListener(v -> pickHour(true));
        row(R.id.parentalTo).setOnClickListener(v -> pickHour(false));
        row(R.id.parentalApps).setOnClickListener(v -> pickApps());
        row(R.id.parentalLockSettings).setOnClickListener(v -> {
            store.setLockSettings(!store.lockSettings());
            refresh();
        });
        row(R.id.parentalUninstall).setOnClickListener(v -> toggleUninstallProtection());
        row(R.id.parentalReset).setOnClickListener(v -> {
            store.resetToday();
            refresh();
        });
        row(R.id.parentalPin).setOnClickListener(v -> askPin(true));
        refresh();
        row(R.id.parentalOn).requestFocus();
    }

    private TextView row(int id) {
        return findViewById(id);
    }

    private String onOff(boolean on) {
        return getString(on ? R.string.on : R.string.off);
    }

    private void refresh() {
        boolean on = store.enabled();
        row(R.id.parentalOn).setText(getString(R.string.parental_state, onOff(on)));
        row(R.id.parentalDaily).setText(getString(R.string.parental_daily, dailyLabel(store.dailyMin())));
        boolean allDay = store.from() < 0;
        row(R.id.parentalFrom).setText(getString(R.string.parental_from,
                allDay ? getString(R.string.parental_all_day) : ParentalPolicy.clock(store.from())));
        row(R.id.parentalTo).setText(getString(R.string.parental_to,
                allDay ? getString(R.string.parental_all_day) : ParentalPolicy.clock(store.to())));
        row(R.id.parentalApps).setText(getString(R.string.parental_apps, store.apps().size()));
        row(R.id.parentalLockSettings).setText(getString(R.string.parental_lock_tv_settings, onOff(store.lockSettings())));
        row(R.id.parentalUninstall).setText(getString(R.string.parental_uninstall_protection, onOff(ParentalAdmin.active(this))));
        row(R.id.parentalReset).setText(getString(R.string.parental_used, (int) (store.usedSec() / 60)));
        row(R.id.parentalStatus).setText(on && !ParentalService.isEnabledInSystem(this) ? R.string.parental_needs_permission
                : on && !ParentalAdmin.active(this) ? R.string.parental_unprotected : R.string.parental_hint);
    }

    private String dailyLabel(int min) {
        return min == 0 ? getString(R.string.parental_unlimited) : getString(R.string.parental_minutes, min);
    }

    private void toggle() {
        boolean on = !store.enabled();
        store.setEnabled(on);
        if (!ParentalService.setEnabledInSystem(this, on) && on) {
            Toast.makeText(this, R.string.parental_needs_permission, Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    /**
     * Switches the device administrator that stops an uninstall. Android only lets its own screen or adb switch it
     * on, and many TVs have no such screen; switching it off needs nothing but having got past the PIN.
     */
    private void toggleUninstallProtection() {
        if (ParentalAdmin.active(this)) {
            ParentalAdmin.remove(this);
            // The system takes a moment to drop it.
            row(R.id.parentalUninstall).postDelayed(this::refresh, 800);
            return;
        }
        Intent add = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ParentalAdmin.name(this));
        store.unlockSettings();   // the parent is here: the system's screen is one of the locked ones
        try {
            askingAdmin = true;
            startActivityForResult(add, 1);
        } catch (ActivityNotFoundException | SecurityException e) {
            askingAdmin = false;
            showAdminCommand();
        }
    }

    private void showAdminCommand() {
        Glass.builder(this)
                .setTitle(getString(R.string.parental_uninstall_protection, onOff(false)))
                .setMessage(R.string.parental_admin_command)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void pickDaily() {
        String[] labels = new String[DAILY_MIN.length];
        int checked = 0;
        for (int i = 0; i < labels.length; i++) {
            labels[i] = dailyLabel(DAILY_MIN[i]);
            if (DAILY_MIN[i] == store.dailyMin()) checked = i;
        }
        Glass.builder(this).setSingleChoiceItems(labels, checked, (d, which) -> {
            store.setDailyMin(DAILY_MIN[which]);
            d.dismiss();
            refresh();
        }).show();
    }

    /** Every half hour, with "all day" first; choosing one end while there are no hours sets a sensible other end. */
    private void pickHour(boolean start) {
        String[] labels = new String[49];
        labels[0] = getString(R.string.parental_all_day);
        for (int i = 1; i < labels.length; i++) labels[i] = ParentalPolicy.clock((i - 1) * 30);
        int current = start ? store.from() : store.to();
        Glass.builder(this).setSingleChoiceItems(labels, current < 0 ? 0 : current / 30 + 1, (d, which) -> {
            if (which == 0) store.setHours(-1, -1);
            else {
                int value = (which - 1) * 30;
                int other = start ? store.to() : store.from();
                if (other < 0) other = start ? 21 * 60 : 19 * 60;
                store.setHours(start ? value : other, start ? other : value);
            }
            d.dismiss();
            refresh();
        }).show();
    }

    /** Package by name of every app with a launcher entry, this launcher left out. */
    private Map<String, String> launchable() {
        PackageManager pm = getPackageManager();
        Map<String, String> byPackage = new java.util.HashMap<>();
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            for (ResolveInfo ri : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0)) {
                String pkg = ri.activityInfo.packageName;
                if (!pkg.equals(getPackageName())) byPackage.put(pkg, ri.loadLabel(pm).toString());
            }
        }
        return byPackage;
    }

    private void preselectYouTube() {
        Set<String> apps = store.apps();
        for (String pkg : launchable().keySet()) {
            if (pkg.startsWith("com.google.android.youtube")) apps.add(pkg);
        }
        store.setApps(apps);
    }

    private void pickApps() {
        Map<String, String> byPackage = launchable();
        Map<String, String> sorted = new TreeMap<>(Collator.getInstance());
        for (Map.Entry<String, String> e : byPackage.entrySet()) sorted.put(e.getValue() + "\n" + e.getKey(), e.getKey());
        List<String> packages = new ArrayList<>(sorted.values());
        String[] labels = new String[packages.size()];
        boolean[] checked = new boolean[packages.size()];
        Set<String> apps = store.apps();
        for (int i = 0; i < labels.length; i++) {
            labels[i] = byPackage.get(packages.get(i));
            checked[i] = apps.contains(packages.get(i));
        }
        Glass.builder(this)
                .setTitle(R.string.parental_apps_title)
                .setMultiChoiceItems(labels, checked, (d, which, on) -> {
                    if (on) apps.add(packages.get(which));
                    else apps.remove(packages.get(which));
                    store.setApps(apps);
                })
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(d -> refresh())
                .show();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (findViewById(R.id.parentalPad).getVisibility() == View.VISIBLE && pad.onKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    private boolean askingAdmin;

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        askingAdmin = false;
        refresh();
    }

    /** Leaving the screen locks it again. */
    @Override
    protected void onStop() {
        super.onStop();
        if (!askingAdmin) finish();
    }
}
