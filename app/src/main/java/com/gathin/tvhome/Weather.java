package com.gathin.tvhome;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/** One weather reading for Home's header: plain data and the pure helpers around it (unit tested). */
final class Weather {
    /** SharedPreferences key (Config.SETTINGS_NAME) of the on-TV switch; config.xml's show_weather is its default. */
    static final String KEY = "show_weather";

    static boolean enabled(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY, ctx.getResources().getBoolean(R.bool.show_weather));
    }

    /**
     * SharedPreferences keys (Config.SETTINGS_NAME) of the place the owner picked on the TV: its name and its
     * coordinates as text. A picked place beats config.xml's weather_city and the network lookup, because a
     * TV without a location often gets the internet provider's city, which can be far off.
     */
    static final String PLACE_NAME_KEY = "weather_place_name";
    static final String PLACE_LAT_KEY = "weather_place_lat";
    static final String PLACE_LON_KEY = "weather_place_lon";

    static boolean hasPicked(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE);
        return p.contains(PLACE_LAT_KEY) && p.contains(PLACE_LON_KEY);
    }

    /** The picked place's name, or "" when none was picked. */
    static String pickedName(Context ctx) {
        return hasPicked(ctx)
                ? ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getString(PLACE_NAME_KEY, "")
                : "";
    }

    /** "Hai Phong, Vietnam": the name, then its region and country, each once and only when there. */
    static String placeLabel(String name, String region, String country) {
        java.util.List<String> kept = new java.util.ArrayList<>();
        String[] parts = {name, region, country};
        for (String part : parts) {
            if (part == null) continue;
            String t = part.trim();
            if (t.isEmpty()) continue;
            boolean seen = false;
            for (String k : kept) if (k.equalsIgnoreCase(t)) seen = true;
            if (!seen) kept.add(t);
        }
        return String.join(", ", kept);
    }

    static final int CLEAR = 0, PARTLY = 1, CLOUDY = 2, FOG = 3, DRIZZLE = 4, RAIN = 5, SNOW = 6, STORM = 7;

    final double tempC;
    final double feelsC;
    final int humidity;
    final double windKmh;
    final int code;
    final boolean day;
    final double minC;
    final double maxC;
    /** The city, or "" when the place came from the TV's last known location and has no name. */
    final String place;
    /** System.currentTimeMillis() when the reading was taken. */
    final long time;

    Weather(double tempC, double feelsC, int humidity, double windKmh, int code, boolean day,
            double minC, double maxC, String place, long time) {
        this.tempC = tempC;
        this.feelsC = feelsC;
        this.humidity = humidity;
        this.windKmh = windKmh;
        this.code = code;
        this.day = day;
        this.minC = minC;
        this.maxC = maxC;
        this.place = place == null ? "" : place;
        this.time = time;
    }

    /** WMO weather interpretation code (Open-Meteo's weather_code) to one of the categories above. */
    static int category(int code) {
        if (code == 0 || code == 1) return CLEAR;
        if (code == 2) return PARTLY;
        if (code == 3) return CLOUDY;
        if (code == 45 || code == 48) return FOG;
        if (code >= 51 && code <= 57) return DRIZZLE;
        if ((code >= 61 && code <= 67) || (code >= 80 && code <= 82)) return RAIN;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return SNOW;
        if (code >= 95 && code <= 99) return STORM;
        return CLOUDY;
    }

    /** Fahrenheit only where the TV's region uses it (US, Liberia, Myanmar); Celsius everywhere else. */
    static boolean useFahrenheit(Locale locale) {
        String c = locale == null ? "" : locale.getCountry();
        return "US".equals(c) || "LR".equals(c) || "MM".equals(c);
    }

    /** "27°" or "81°", rounded, with no unit letter: the header is small and the unit follows the region. */
    static String formatTemp(double celsius, boolean fahrenheit) {
        double v = fahrenheit ? celsius * 9.0 / 5.0 + 32.0 : celsius;
        long n = Math.round(v);
        return n + "\u00B0";
    }

    /** How often the reading is fetched again, in minutes; chosen in Settings (SharedPreferences Config.SETTINGS_NAME). */
    static final String REFRESH_KEY = "weather_refresh_min";
    static final int[] REFRESH_MINUTES = {5, 15, 30, 60};
    static final int REFRESH_DEFAULT = 30;

    /** The saved interval when it is one of the offered values, else the default. */
    static int refreshMinutes(Context ctx) {
        int v = ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getInt(REFRESH_KEY, REFRESH_DEFAULT);
        for (int m : REFRESH_MINUTES) if (m == v) return v;
        return REFRESH_DEFAULT;
    }

    /** A reading older than this is no longer shown: a stale temperature is worse than none. */
    static final long MAX_AGE_MS = 3L * 60 * 60 * 1000;

    static boolean fresh(long readingTime, long now) {
        return readingTime > 0 && now - readingTime >= 0 && now - readingTime <= MAX_AGE_MS;
    }
}
