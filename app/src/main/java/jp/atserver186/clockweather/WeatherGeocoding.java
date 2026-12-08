package jp.atserver186.clockweather;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

final class WeatherGeocoding {
    private static final String SEARCH_URL = "https://geocoding-api.open-meteo.com/v1/search";
    private final WeatherHttp http;

    WeatherGeocoding(WeatherHttp http) {
        this.http = http;
    }

    List<Region> search(String query, String language) throws IOException, JSONException {
        // Two-character searches are exact. Try the official Japanese city name when
        // GeoNames only has the full municipal spelling.
        String firstQuery = "東京".equals(query) ? "東京都" : query;
        List<Region> matches = find(firstQuery, language);
        if (matches.isEmpty() && query.equals(firstQuery) && mightBeShortJapaneseCityName(query)) {
            return find(query + "市", language);
        }
        return matches;
    }

    private static boolean mightBeShortJapaneseCityName(String query) {
        int count = query.codePointCount(0, query.length());
        if (count < 2 || count > 6 || query.endsWith("市") || query.endsWith("区")
                || query.endsWith("町") || query.endsWith("村") || query.endsWith("都")
                || query.endsWith("道") || query.endsWith("府") || query.endsWith("県")) return false;
        Character.UnicodeBlock first = Character.UnicodeBlock.of(query.codePointAt(0));
        return first == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                || first == Character.UnicodeBlock.HIRAGANA || first == Character.UnicodeBlock.KATAKANA;
    }

    private List<Region> find(String query, String language) throws IOException, JSONException {
        String address = SEARCH_URL + "?count=10&format=json&name=" + URLEncoder.encode(query, "UTF-8")
                + "&language=" + URLEncoder.encode(language, "UTF-8");
        JSONArray results = WeatherHttp.parseObject(http.get(address)).optJSONArray("results");
        if (results == null) return Collections.emptyList();
        List<Region> places = new ArrayList<>();
        for (int i = 0; i < results.length(); i++) {
            JSONObject result = results.optJSONObject(i);
            if (result == null) continue;
            String name = result.optString("name", "");
            double latitude = result.optDouble("latitude");
            double longitude = result.optDouble("longitude");
            if (name.trim().isEmpty() || !(latitude >= -90 && latitude <= 90
                    && longitude >= -180 && longitude <= 180)) continue;
            String admin = result.optString("admin1", "");
            String country = result.optString("country", result.optString("country_code", ""));
            String detail = admin.isEmpty() || admin.equals(name) ? country
                    : country.isEmpty() ? admin : admin + ", " + country;
            places.add(new Region(name, latitude, longitude, result.optString("timezone", ""), detail));
        }
        return Collections.unmodifiableList(places);
    }
}
