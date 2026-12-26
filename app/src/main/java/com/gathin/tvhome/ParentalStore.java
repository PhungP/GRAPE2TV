package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** What the parent chose and how much was watched today, in the launcher's own "parental" preferences. */
final class ParentalStore {
    static final int DEFAULT_DAILY_MIN = 60;
    private static final int TRIES = 5;
    private static final long WAIT_MS = 60_000L;
    static final long SETTINGS_UNLOCK_MS = 5 * 60_000L;

    private final SharedPreferences p;

    ParentalStore(Context ctx) {
        p = ctx.getSharedPreferences("parental", Context.MODE_PRIVATE);
    }

    boolean enabled() { return p.getBoolean("enabled", false) && hasPin(); }
    void setEnabled(boolean on) { p.edit().putBoolean("enabled", on).apply(); }

    int dailyMin() { return p.getInt("daily_min", DEFAULT_DAILY_MIN); }
    void setDailyMin(int v) { p.edit().putInt("daily_min", v).apply(); }

    int from() { return p.getInt("from_min", -1); }
    int to() { return p.getInt("to_min", -1); }
    void setHours(int from, int to) { p.edit().putInt("from_min", from).putInt("to_min", to).apply(); }

    Set<String> apps() { return new HashSet<>(p.getStringSet("apps", new HashSet<>())); }
    void setApps(Set<String> apps) { p.edit().putStringSet("apps", new HashSet<>(apps)).apply(); }

    boolean lockSettings() { return p.getBoolean("lock_settings", true); }
    void setLockSettings(boolean on) { p.edit().putBoolean("lock_settings", on).apply(); }

    boolean settingsUnlocked() {
        long left = p.getLong("settings_until", 0) - System.currentTimeMillis();
        return left > 0 && left <= SETTINGS_UNLOCK_MS;
    }

    void unlockSettings() { p.edit().putLong("settings_until", System.currentTimeMillis() + SETTINGS_UNLOCK_MS).apply(); }

    // ---- today ----------------------------------------------------------------------------------------

    /** Forgets yesterday's use and any time added. */
    private void rollDay() {
        String today = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        if (!today.equals(p.getString("day", ""))) {
            p.edit().putString("day", today).putLong("used_sec", 0).putLong("bonus_sec", 0).apply();
        }
    }

    long usedSec() { rollDay(); return p.getLong("used_sec", 0); }
    long bonusSec() { rollDay(); return p.getLong("bonus_sec", 0); }

    /** Watched time comes out of the added time first, then out of the day's allowance. */
    void consume(long sec) {
        long bonus = bonusSec();
        if (bonus > 0) p.edit().putLong("bonus_sec", Math.max(0, bonus - sec)).apply();
        else p.edit().putLong("used_sec", usedSec() + sec).apply();
    }

    void addBonusMin(int min) { p.edit().putLong("bonus_sec", bonusSec() + min * 60L).apply(); }
    void resetToday() { rollDay(); p.edit().putLong("used_sec", 0).putLong("bonus_sec", 0).apply(); }

    static int nowMinutes() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    ParentalPolicy.Verdict verdict() {
        return ParentalPolicy.check(nowMinutes(), usedSec(), dailyMin(), from(), to(), bonusSec());
    }

    long remainingSec() {
        return ParentalPolicy.remainingSec(nowMinutes(), usedSec(), dailyMin(), from(), to(), bonusSec());
    }

    // ---- PIN ------------------------------------------------------------------------------------------

    boolean hasPin() { return p.contains("pin_hash"); }

    void setPin(String pin) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        String s = hex(salt);
        p.edit().putString("pin_salt", s).putString("pin_hash", hash(s, pin)).putInt("fails", 0).apply();
    }

    /** Seconds to wait before another try after too many wrong ones; 0 when a try is allowed. */
    int waitSec() {
        long left = p.getLong("wait_until", 0) - System.currentTimeMillis();
        return left > 0 && left <= WAIT_MS ? (int) ((left + 999) / 1000) : 0;
    }

    boolean checkPin(String pin) {
        if (waitSec() > 0 || !hasPin()) return false;
        if (hash(p.getString("pin_salt", ""), pin).equals(p.getString("pin_hash", ""))) {
            p.edit().putInt("fails", 0).apply();
            return true;
        }
        int fails = p.getInt("fails", 0) + 1;
        if (fails >= TRIES) p.edit().putInt("fails", 0).putLong("wait_until", System.currentTimeMillis() + WAIT_MS).apply();
        else p.edit().putInt("fails", fails).apply();
        return false;
    }

    static String hash(String salt, String pin) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest((salt + ':' + pin).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder b = new StringBuilder();
        for (byte x : bytes) b.append(String.format(Locale.US, "%02x", x & 0xFF));
        return b.toString();
    }
}
