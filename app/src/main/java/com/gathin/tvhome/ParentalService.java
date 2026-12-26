package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Parental control: learns which app is in front, counts the time watched in the apps the parent chose and puts
 * the lock screen over them when the time is up. It reads window changes only, never what is on screen, and it
 * filters no keys.
 */
public class ParentalService extends AccessibilityService {
    private static final long TICK_MS = 5_000L;
    private static final long WARN_SEC = 5 * 60L;
    private static final String SERVICES = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Set<String> settingsPackages = new HashSet<>(Arrays.asList(
            "com.android.tv.settings", "com.android.settings",
            "com.android.packageinstaller", "com.google.android.packageinstaller"));
    private ParentalStore store;
    private String front;
    private long lastTick;
    private long lastBlock;
    private boolean dreaming;
    private boolean warned;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            long now = SystemClock.elapsedRealtime();
            long sec = Math.min(TICK_MS * 2, now - lastTick) / 1000;
            lastTick = now;
            PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (store.enabled() && !dreaming && power.isInteractive() && store.apps().contains(front)) {
                store.consume(sec);
            }
            evaluate();
        }
    };

    private final BroadcastReceiver dreams = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            dreaming = Intent.ACTION_DREAMING_STARTED.equals(intent.getAction());
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        store = new ParentalStore(this);
        ResolveInfo settings = getPackageManager().resolveActivity(new Intent(Settings.ACTION_SETTINGS), 0);
        if (settings != null && settings.activityInfo != null) settingsPackages.add(settings.activityInfo.packageName);
        settingsPackages.remove(getPackageName());
        IntentFilter filter = new IntentFilter(Intent.ACTION_DREAMING_STARTED);
        filter.addAction(Intent.ACTION_DREAMING_STOPPED);
        registerReceiver(dreams, filter);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (store == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        if (event.getPackageName() == null || event.getClassName() == null) return;
        String pkg = event.getPackageName().toString();
        boolean guarded = !pkg.equals(getPackageName()) && (settingsPackages.contains(pkg) || store.apps().contains(pkg));
        // A keyboard or a popup over an app is not a change of app: only activities (or a guarded package) are.
        if (!guarded && !isActivity(pkg, event.getClassName().toString())) return;
        if (!pkg.equals(front)) {
            front = pkg;
            warned = false;
            lastTick = SystemClock.elapsedRealtime();
        }
        evaluate();
    }

    private boolean isActivity(String pkg, String cls) {
        try {
            getPackageManager().getActivityInfo(new ComponentName(pkg, cls), 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Locks or warns for the app in front, and keeps ticking while it is one that is limited. */
    private void evaluate() {
        handler.removeCallbacks(tick);
        if (!store.enabled() || front == null) return;
        if (settingsPackages.contains(front) && store.lockSettings()) {
            if (!store.settingsUnlocked()) block(ParentalLockActivity.REASON_SETTINGS);
            handler.postDelayed(tick, TICK_MS);
            return;
        }
        if (!store.apps().contains(front)) return;
        ParentalPolicy.Verdict verdict = store.verdict();
        if (verdict != ParentalPolicy.Verdict.ALLOWED) {
            block(verdict == ParentalPolicy.Verdict.OUTSIDE_HOURS
                    ? ParentalLockActivity.REASON_HOURS : ParentalLockActivity.REASON_TIME);
        } else {
            long left = store.remainingSec();
            if (left > WARN_SEC) warned = false;
            else if (!warned) {
                warned = true;
                Toast.makeText(this, getString(R.string.parental_warning, (int) Math.max(1, (left + 59) / 60)),
                        Toast.LENGTH_LONG).show();
            }
        }
        handler.postDelayed(tick, TICK_MS);
    }

    private void block(String reason) {
        long now = SystemClock.elapsedRealtime();
        if (now - lastBlock < 1500) return;
        lastBlock = now;
        AudioManager audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PAUSE));
        audio.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PAUSE));
        startActivity(new Intent(this, ParentalLockActivity.class)
                .putExtra(ParentalLockActivity.EXTRA_REASON, reason)
                .putExtra(ParentalLockActivity.EXTRA_PACKAGE, front)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(tick);
        if (store != null) unregisterReceiver(dreams);
        super.onDestroy();
    }

    // ---- switching the service on and off -------------------------------------------------------------

    static boolean isEnabledInSystem(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        if (Settings.Secure.getInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) return false;
        return listed(ctx).contains(new ComponentName(ctx, ParentalService.class));
    }

    private static List<ComponentName> listed(Context ctx) {
        String flat = Settings.Secure.getString(ctx.getContentResolver(), SERVICES);
        List<ComponentName> out = new ArrayList<>();
        if (flat != null) {
            for (String part : flat.split(":")) {
                ComponentName c = ComponentName.unflattenFromString(part);
                if (c != null) out.add(c);
            }
        }
        return out;
    }

    /**
     * Adds or removes this service in the system's accessibility list, keeping the others. Needs
     * WRITE_SECURE_SETTINGS (adb shell pm grant); false when the list is not as asked afterwards.
     */
    static boolean setEnabledInSystem(Context ctx, boolean on) {
        if (ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS)
                != PackageManager.PERMISSION_GRANTED) {
            return isEnabledInSystem(ctx) == on;
        }
        try {
            ComponentName mine = new ComponentName(ctx, ParentalService.class);
            List<ComponentName> all = listed(ctx);
            all.remove(mine);
            if (on) all.add(mine);
            StringBuilder value = new StringBuilder();
            for (ComponentName c : all) {
                if (value.length() > 0) value.append(':');
                value.append(c.flattenToString());
            }
            ContentResolver cr = ctx.getContentResolver();
            Settings.Secure.putString(cr, SERVICES, value.toString());
            if (on) Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1);
            return isEnabledInSystem(ctx) == on;
        } catch (SecurityException e) {
            return false;
        }
    }

    /** Puts the service back after a force stop or an update took it off the list. */
    static void ensure(Context ctx) {
        if (new ParentalStore(ctx).enabled() && !isEnabledInSystem(ctx)) setEnabledInSystem(ctx, true);
    }
}
