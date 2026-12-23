package com.gathin.tvhome.m3;

import android.content.Context;
import android.content.SharedPreferences;

import com.gathin.tvhome.R;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The weather by the clock, off until a town is picked in Launcher settings. It comes from Open-Meteo.com (free for
 * non-commercial use, no key), which gets the town's position rounded to about a kilometre and nothing else.
 */
final class M3Weather {
    private static final long FRESH_MS = 60 * 60_000L, RETRY_MS = 10 * 60_000L, SHOW_MS = 3 * FRESH_MS;
    /** When the last try started, so a TV without internet doesn't ask at every tick. */
    private static volatile long tried;

    private M3Weather() { }

    static final class Place {
        String name = "", where = "";
        double lat, lon;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(M3Data.PREFS, Context.MODE_PRIVATE);
    }

    static boolean on(Context c) { return prefs(c).contains("weather_at"); }

    static String place(Context c) { return prefs(c).getString("weather_place", ""); }

    static boolean fahrenheit(Context c) {
        return M3Data.opt(c, "weather_f", "US".equals(Locale.getDefault().getCountry()));
    }

    static void set(Context c, Place p) {
        prefs(c).edit().putString("weather_place", p.name).putString("weather_at", position(p.lat, p.lon))
                .remove("weather_now").remove("weather_time").apply();
        tried = 0;
        M3Data.bumpSettings(c);
    }

    static void clear(Context c) {
        prefs(c).edit().remove("weather_place").remove("weather_at").remove("weather_now").remove("weather_time").apply();
        M3Data.bumpSettings(c);
    }

    /** The query's two numbers, to two decimals: about a kilometre, plenty for the weather. */
    static String position(double lat, double lon) {
        return String.format(Locale.ROOT, "latitude=%.2f&longitude=%.2f", lat, lon);
    }

    /** Towns by that name, null when the service can't be reached. */
    static List<Place> search(String town) {
        try {
            String s = M3Data.fetch("https://geocoding-api.open-meteo.com/v1/search?count=6&format=json&language="
                    + Locale.getDefault().getLanguage() + "&name=" + java.net.URLEncoder.encode(town, "UTF-8"));
            return s == null ? null : places(s);
        } catch (JSONException | java.io.UnsupportedEncodingException e) {
            return null;
        }
    }

    static List<Place> places(String json) throws JSONException {
        List<Place> out = new ArrayList<>();
        JSONArray a = new JSONObject(json).optJSONArray("results");    // left out when there are none
        for (int i = 0; a != null && i < a.length(); i++) {
            JSONObject o = a.getJSONObject(i);
            Place p = new Place();
            p.name = o.getString("name");
            String where = M3Data.join(", ", o.optString("admin1"), o.optString("country"));
            p.where = where == null ? "" : where;
            p.lat = o.getDouble("latitude");
            p.lon = o.getDouble("longitude");
            out.add(p);
        }
        return out;
    }

    static boolean due(Context c) {
        long now = System.currentTimeMillis();
        return on(c) && Math.abs(now - prefs(c).getLong("weather_time", 0)) > FRESH_MS && Math.abs(now - tried) > RETRY_MS;
    }

    /** Off the main thread. Keeps the last weather when it fails; label() drops it once it's old. */
    static void refresh(Context c) {
        tried = System.currentTimeMillis();
        String at = prefs(c).getString("weather_at", null);
        if (at == null) return;
        String s = M3Data.fetch("https://api.open-meteo.com/v1/forecast?" + at + "&current=temperature_2m,weather_code,is_day");
        try {
            if (s == null) return;
            String now = current(s);
            if (at.equals(prefs(c).getString("weather_at", null)))      // the town may have changed meanwhile
                prefs(c).edit().putString("weather_now", now).putLong("weather_time", System.currentTimeMillis()).apply();
        } catch (JSONException ignored) { }
    }

    /** "12.2|3|0": Celsius, the WMO weather code, day or night. */
    static String current(String json) throws JSONException {
        JSONObject o = new JSONObject(json).getJSONObject("current");
        return o.getDouble("temperature_2m") + "|" + o.getInt("weather_code") + "|" + o.getInt("is_day");
    }

    /** "12°", or null when it's off or there is nothing recent to show. */
    static String label(Context c) {
        String now = prefs(c).getString("weather_now", null);
        if (!on(c) || now == null || Math.abs(System.currentTimeMillis() - prefs(c).getLong("weather_time", 0)) > SHOW_MS) return null;
        return degrees(Double.parseDouble(now.split("\\|")[0]), fahrenheit(c));
    }

    static String degrees(double celsius, boolean fahrenheit) {
        return Math.round(fahrenheit ? celsius * 9 / 5 + 32 : celsius) + "°";
    }

    static int icon(Context c) {
        String[] now = prefs(c).getString("weather_now", "0|0|1").split("\\|");
        return icon(Integer.parseInt(now[1]), "1".equals(now[2]));
    }

    /** WMO weather codes, as Open-Meteo gives them. */
    static int icon(int code, boolean day) {
        if (code <= 1) return day ? R.drawable.m3_wx_sun : R.drawable.m3_wx_moon;
        if (code == 2) return day ? R.drawable.m3_wx_partly : R.drawable.m3_wx_cloud;
        if (code == 45 || code == 48) return R.drawable.m3_wx_fog;
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return R.drawable.m3_wx_snow;
        if (code >= 95) return R.drawable.m3_wx_thunder;
        if (code >= 51) return R.drawable.m3_wx_rain;
        return R.drawable.m3_wx_cloud;
    }
}
