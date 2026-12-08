package jp.atserver186.clockweather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class WeatherClient {
    private static final String FORECAST_URL = "https://api.open-meteo.com/v1/forecast";
    private final WeatherHttp http;

    WeatherClient(WeatherHttp http) {
        this.http = http;
    }

    String fetch(Region region) throws IOException {
        return http.get(FORECAST_URL + "?latitude=" + region.latitude
                + "&longitude=" + region.longitude
                + "&current=temperature_2m,apparent_temperature,weather_code"
                + "&hourly=precipitation_probability"
                + "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset"
                + "&timezone=auto&timeformat=unixtime&forecast_days=2");
    }

    static WeatherSnapshot parse(String response, Region region, long fetchedAt) throws JSONException {
        JSONObject root = WeatherHttp.parseObject(response);
        JSONObject current = root.getJSONObject("current");
        long modelTime = current.getLong("time");
        double temperature = current.getDouble("temperature_2m");
        if (Double.isNaN(temperature) || Double.isInfinite(temperature)) {
            throw new JSONException("Invalid current temperature");
        }
        int code = current.optInt("weather_code", -1);
        String zoneId = root.optString("timezone", "");
        if (zoneId.isEmpty() || root.isNull("timezone")) zoneId = region.zoneId;
        int offsetSeconds = root.getInt("utc_offset_seconds");
        if (Math.abs((long) offsetSeconds) > 86_400) throw new JSONException("Invalid UTC offset");

        JSONObject daily = root.optJSONObject("daily");
        JSONArray dates = array(daily, "time");
        JSONArray highs = array(daily, "temperature_2m_max");
        JSONArray lows = array(daily, "temperature_2m_min");
        JSONArray sunrises = array(daily, "sunrise");
        JSONArray sunsets = array(daily, "sunset");
        long currentDay = WeatherSnapshot.localDay((modelTime + offsetSeconds) * 1000);
        int todayIndex = -1;
        List<WeatherSnapshot.SolarTimes> solar = new ArrayList<>();
        for (int i = 0; dates != null && i < dates.length(); i++) {
            if (dates.isNull(i)) continue;
            long day = WeatherSnapshot.localDay((dates.getLong(i) + offsetSeconds) * 1000);
            if (day == currentDay) todayIndex = i;
            long sunrise = sunrises == null ? 0 : sunrises.optLong(i);
            long sunset = sunsets == null ? 0 : sunsets.optLong(i);
            if (sunrise != 0 && sunset != 0) {
                solar.add(new WeatherSnapshot.SolarTimes(day, sunrise * 1000, sunset * 1000));
            }
        }
        double high = todayIndex < 0 || highs == null ? Double.NaN : highs.optDouble(todayIndex);
        double low = todayIndex < 0 || lows == null ? Double.NaN : lows.optDouble(todayIndex);
        return new WeatherSnapshot(code, temperature, current.optDouble("apparent_temperature"), high, low,
                precipitationFor(array(root.optJSONObject("hourly"), "time"),
                        array(root.optJSONObject("hourly"), "precipitation_probability"), modelTime),
                fetchedAt, zoneId, offsetSeconds, solar.toArray(new WeatherSnapshot.SolarTimes[0]), null);
    }

    private static JSONArray array(JSONObject source, String name) {
        return source == null ? null : source.optJSONArray(name);
    }

    private static int precipitationFor(JSONArray hours, JSONArray probabilities, long modelTime) {
        if (hours == null || probabilities == null) return -1;
        // The provider timestamps probability at the end of the period it describes.
        for (int i = 0; i < hours.length(); i++) {
            if (hours.optLong(i) <= modelTime) continue;
            int value = probabilities.optInt(i, -1);
            return value >= 0 && value <= 100 ? value : -1;
        }
        return -1;
    }
}
