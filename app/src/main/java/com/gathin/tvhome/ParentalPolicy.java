package com.gathin.tvhome;

/** The parental limits as plain arithmetic: a daily number of minutes and the hours of the day watching is allowed. */
final class ParentalPolicy {
    enum Verdict { ALLOWED, OUTSIDE_HOURS, NO_TIME_LEFT }

    private ParentalPolicy() {
    }

    private static final int DAY = 24 * 60;

    /** Minutes of the day; a negative or equal pair means all day, from after to wraps past midnight. */
    static boolean inHours(int now, int from, int to) {
        if (from < 0 || to < 0 || from == to) return true;
        return from < to ? now >= from && now < to : now >= from || now < to;
    }

    /** {@code bonusSec} is time a parent added with the PIN: it passes both limits while it lasts. */
    static Verdict check(int now, long usedSec, int dailyMin, int from, int to, long bonusSec) {
        if (bonusSec > 0) return Verdict.ALLOWED;
        if (!inHours(now, from, to)) return Verdict.OUTSIDE_HOURS;
        if (dailyMin > 0 && usedSec >= dailyMin * 60L) return Verdict.NO_TIME_LEFT;
        return Verdict.ALLOWED;
    }

    /** Seconds until the screen locks if watching goes on; Long.MAX_VALUE when neither limit is set. */
    static long remainingSec(int now, long usedSec, int dailyMin, int from, int to, long bonusSec) {
        long left = 0;
        if (inHours(now, from, to)) {
            left = Long.MAX_VALUE;
            if (dailyMin > 0) left = Math.max(0, dailyMin * 60L - usedSec);
            if (from >= 0 && to >= 0 && from != to) left = Math.min(left, ((to - now + DAY) % DAY) * 60L);
        }
        return Math.max(left, bonusSec);
    }

    static String clock(int minutes) {
        return String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60);
    }
}
