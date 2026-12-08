package jp.atserver186.clockweather;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

import java.util.Map;

final class WeatherCache {
    private static final int MAX_REGIONS = 8;
    private final SharedPreferences preferences;

    WeatherCache(Context context) {
        preferences = context.getSharedPreferences("weather_cache", Context.MODE_PRIVATE);
    }

    WeatherSnapshot get(Region region) {
        String cached = preferences.getString(region.cacheKey(), "");
        int separator = cached.indexOf('\n');
        if (separator < 0) return null;
        try {
            long fetchedAt = Long.parseLong(cached.substring(0, separator));
            return WeatherClient.parse(cached.substring(separator + 1), region, fetchedAt);
        } catch (JSONException | NumberFormatException error) {
            preferences.edit().remove(region.cacheKey()).apply();
            return null;
        }
    }

    void save(Region region, String response, long fetchedAt) {
        String key = region.cacheKey();
        SharedPreferences.Editor edit = preferences.edit();
        Map<String, ?> entries = preferences.getAll();
        if (!entries.containsKey(key) && entries.size() >= MAX_REGIONS) {
            String oldest = null;
            long oldestTime = Long.MAX_VALUE;
            for (Map.Entry<String, ?> entry : entries.entrySet()) {
                long timestamp = fetchedAt(entry.getValue());
                if (timestamp < oldestTime) {
                    oldest = entry.getKey();
                    oldestTime = timestamp;
                }
            }
            if (oldest != null) edit.remove(oldest);
        }
        edit.putString(key, fetchedAt + "\n" + response).apply();
    }

    private static long fetchedAt(Object entry) {
        if (!(entry instanceof String)) return Long.MIN_VALUE;
        String data = (String) entry;
        int separator = data.indexOf('\n');
        if (separator < 0) return Long.MIN_VALUE;
        try {
            return Long.parseLong(data.substring(0, separator));
        } catch (NumberFormatException error) {
            return Long.MIN_VALUE;
        }
    }
}
