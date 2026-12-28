package com.mohamed.motimer;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Saved timers and finished work, kept on the phone. */
final class Store {
    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("motimer", Context.MODE_PRIVATE);
    }

    static JSONArray array(Context c, String key) {
        try {
            return new JSONArray(prefs(c).getString(key, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    static void save(Context c, String key, Object value) {
        prefs(c).edit().putString(key, value.toString()).apply();
    }

    static JSONArray presets(Context c) {
        if (!prefs(c).contains("presets")) {
            JSONArray first = new JSONArray();
            first.put(preset(1, "Study", 45, 4, 5, true));
            save(c, "presets", first);
        }
        return array(c, "presets");
    }

    static JSONObject preset(long id, String name, int minutes, int rounds, int rest, boolean auto) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id).put("name", name).put("minutes", minutes)
                    .put("rounds", rounds).put("rest", rest).put("auto", auto);
        } catch (JSONException ignored) {
        }
        return o;
    }

    static final long STOPWATCH = -100000;

    /** Negative ids are one-tap timers that are never saved: minus the minutes, or the stopwatch. */
    static JSONObject find(Context c, long id) {
        if (id == STOPWATCH) return preset(id, "Stopwatch", 0, 1, 0, false);
        if (id < 0) return preset(id, "Quick " + -id, (int) -id, 1, 0, true);
        JSONArray all = presets(c);
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o.optLong("id") == id) return o;
        }
        return null;
    }

    /** Replaces the preset with the same id, adds it if new. A null value deletes it. */
    static void put(Context c, long id, JSONObject value) {
        JSONArray all = presets(c);
        JSONArray result = new JSONArray();
        boolean found = false;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (o.optLong("id") != id) {
                result.put(o);
            } else {
                found = true;
                if (value != null) result.put(value);
            }
        }
        if (!found && value != null) result.put(value);
        save(c, "presets", result);
    }

    static String day(long time) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(time));
    }

    static void log(Context c, String name, long millis, boolean fullRound) {
        if (millis < 60000 && !fullRound) return;
        JSONArray all = array(c, "log");
        try {
            all.put(new JSONObject().put("day", day(System.currentTimeMillis()))
                    .put("name", name).put("ms", Math.max(0, millis)).put("full", fullRound));
        } catch (JSONException ignored) {
        }
        save(c, "log", all);
    }

    /** {minutes, full rounds} of one day. */
    static long[] totals(Context c, String day) {
        JSONArray all = array(c, "log");
        long ms = 0;
        long rounds = 0;
        for (int i = 0; i < all.length(); i++) {
            JSONObject o = all.optJSONObject(i);
            if (!day.equals(o.optString("day"))) continue;
            ms += o.optLong("ms");
            if (o.optBoolean("full")) rounds++;
        }
        return new long[]{ms / 60000, rounds};
    }

    static String time(long millis) {
        long s = (millis + 999) / 1000;
        if (s >= 3600) return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }
}
