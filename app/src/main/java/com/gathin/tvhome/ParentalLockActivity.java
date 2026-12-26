package com.gathin.tvhome;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The screen shown when the time is up: the parent's PIN adds time, anything else leads back Home. */
public class ParentalLockActivity extends Activity {
    static final String EXTRA_REASON = "reason";
    static final String EXTRA_PACKAGE = "package";
    static final String REASON_TIME = "time";
    static final String REASON_HOURS = "hours";
    static final String REASON_SETTINGS = "settings";

    private ParentalStore store;
    private PinPad pad;
    private TextView message;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new ParentalStore(this);
        setContentView(R.layout.activity_parental_lock);
        String reason = String.valueOf(getIntent().getStringExtra(EXTRA_REASON));
        TextView title = findViewById(R.id.lockTitle);
        title.setText(REASON_SETTINGS.equals(reason) ? R.string.parental_lock_settings
                : REASON_HOURS.equals(reason) ? R.string.parental_lock_hours : R.string.parental_lock_time);
        message = findViewById(R.id.lockMessage);
        pad = new PinPad(this);
        ((LinearLayout) findViewById(R.id.lockPad)).addView(pad);
        pad.setListener(pin -> {
            if (store.checkPin(pin)) unlock(reason);
            else message.setText(store.waitSec() > 0 ? getString(R.string.parental_pin_wait, store.waitSec())
                    : getString(R.string.parental_pin_wrong));
        });
        findViewById(R.id.lockHome).setOnClickListener(v -> goHome());
        pad.focusFirst();
    }

    private void unlock(String reason) {
        if (REASON_SETTINGS.equals(reason)) {
            store.unlockSettings();
            open(new Intent(Settings.ACTION_SETTINGS));
            return;
        }
        pad.setVisibility(View.GONE);
        message.setText(R.string.parental_add_time);
        findViewById(R.id.lockAdd).setVisibility(View.VISIBLE);
        int[] ids = {R.id.add15, R.id.add30, R.id.add60};
        int[] minutes = {15, 30, 60};
        for (int i = 0; i < ids.length; i++) {
            int min = minutes[i];
            TextView b = findViewById(ids[i]);
            b.setText(getString(R.string.parental_add_minutes, min));
            b.setOnClickListener(v -> {
                store.addBonusMin(min);
                String pkg = getIntent().getStringExtra(EXTRA_PACKAGE);
                PackageManager pm = getPackageManager();
                Intent launch = pkg == null ? null : pm.getLeanbackLaunchIntentForPackage(pkg);
                if (launch == null && pkg != null) launch = pm.getLaunchIntentForPackage(pkg);
                if (launch != null) open(launch);
                else goHome();
            });
        }
        findViewById(R.id.add15).requestFocus();
    }

    private void open(Intent intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            finish();
        } catch (ActivityNotFoundException | SecurityException e) {
            goHome();
        }
    }

    private void goHome() {
        startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        finish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (pad.getVisibility() == View.VISIBLE && pad.onKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    /** Back must not reveal the app underneath. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        goHome();
    }
}
