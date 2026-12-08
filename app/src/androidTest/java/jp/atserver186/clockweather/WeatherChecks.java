package jp.atserver186.clockweather;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import org.json.JSONException;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

final class WeatherChecks {
    // 2026-12-02 in Tokyo. Unix timestamps for daily boundaries, forecast hours and sun events.
    private static final String FORECAST = "{"
            + "\"timezone\":\"Asia/Tokyo\",\"utc_offset_seconds\":32400,"
            + "\"current\":{\"time\":1796213700,\"temperature_2m\":12.5,\"weather_code\":2},"
            + "\"hourly\":{\"time\":[1796212800,1796216400,1796220000],"
            + "\"precipitation_probability\":[22,17,10]},"
            + "\"daily\":{\"time\":[1796137200,1796223600],"
            + "\"temperature_2m_max\":[17.1,19.4],\"temperature_2m_min\":[8.8,9.6],"
            + "\"sunrise\":[1796160785,1796247238],\"sunset\":[1796196471,1796282864]}}";
    private static final long FETCHED_AT = 1796213750000L;

    static void run(Context context) throws JSONException, ParseException {
        wmoGroups();
        WeatherSnapshot current = WeatherClient.parse(FORECAST, Region.DEFAULT, FETCHED_AT);
        verify(Double.isNaN(current.apparentC), "older cached forecasts have no apparent temperature");
        verify(WeatherClient.parse(FORECAST.replace("\"temperature_2m\":", "\"apparent_temperature\":-1.5,\"temperature_2m\":"),
                Region.DEFAULT, FETCHED_AT).apparentC == -1.5, "provider apparent temperature");
        verify("Asia/Tokyo".equals(current.zoneId), "provider IANA time zone");
        verify(current.temperatureC == 12.5 && current.highC == 17.1 && current.lowC == 8.8,
                "current and daily temperatures");
        verify(current.precipitation == 17, "precipitation for the current hourly interval");
        verify(current.fetchedAt == FETCHED_AT && current.kind == WeatherKind.CLOUD
                && current.conditionRes() == R.string.weather_partly_cloudy, "current condition and update time");
        verify(!current.isDay(1796160784999L) && current.isDay(1796160785000L), "sunrise threshold");
        verify(current.isDay(1796196470999L) && !current.isDay(1796196471000L), "sunset threshold");
        verify(!current.isDay(1796247237999L) && current.isDay(1796247238000L), "next day's sunrise");
        verify(current.isDay(utc("2026-12-03T21:00:00")) && !current.isDay(utc("2026-12-04T09:00:00")),
                "stale solar times fall back to 06:00–18:00 in the forecast region");
        verify(WeatherSnapshot.isLocalDay("America/New_York", utc("2026-06-01T10:30:00"))
                        && !WeatherSnapshot.isLocalDay("America/New_York", utc("2026-12-01T10:30:00")),
                "local-hours fallback observes DST");

        for (WeatherKind kind : WeatherKind.values()) {
            WeatherSnapshot day = WeatherSnapshot.mock(kind, true, "Asia/Tokyo", FETCHED_AT);
            WeatherSnapshot night = WeatherSnapshot.mock(kind, false, "Asia/Tokyo", FETCHED_AT);
            verify(day.kind == kind && night.kind == kind && day.isDay(0)
                    && !night.isDay(Long.MAX_VALUE), "mock fixtures for " + kind);
        }
        testCache(context);
    }

    private static void wmoGroups() {
        verifyGroup(WeatherKind.CLEAR, 0, 1);
        verifyGroup(WeatherKind.CLOUD, 2, 3);
        verifyGroup(WeatherKind.FOG, 45, 48);
        verifyGroup(WeatherKind.RAIN, 51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82);
        verifyGroup(WeatherKind.SNOW, 71, 73, 75, 77, 85, 86);
        verifyGroup(WeatherKind.THUNDER, 95, 96, 99);
        verifyGroup(WeatherKind.UNKNOWN, -1, 999);
    }

    private static void verifyGroup(WeatherKind kind, int... codes) {
        for (int code : codes) verify(WeatherKind.fromWmo(code) == kind, "WMO group for " + code);
    }

    private static void testCache(Context context) {
        SharedPreferences scratch = context.getSharedPreferences("weather_instrumentation_cache", Context.MODE_PRIVATE);
        Context isolated = new ContextWrapper(context) {
            @Override
            public SharedPreferences getSharedPreferences(String name, int mode) {
                return scratch;
            }
        };
        scratch.edit().clear().commit();
        try {
            new WeatherCache(isolated).save(Region.DEFAULT, FORECAST, FETCHED_AT);
            WeatherSnapshot restored = new WeatherCache(isolated).get(Region.DEFAULT);
            verify(restored != null && restored.fetchedAt == FETCHED_AT && restored.temperatureC == 12.5,
                    "last successful forecast survives cache object recreation");
            verify(new WeatherCache(isolated).get(new Region("London", 51.5085, -0.1257, "Europe/London")) == null,
                    "a different region does not display cached Tokyo weather");
        } finally {
            scratch.edit().clear().commit();
        }
    }

    private static long utc(String timestamp) throws ParseException {
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT);
        formatter.setTimeZone(TimeZone.getTimeZone("UTC"));
        return formatter.parse(timestamp).getTime();
    }

    private static void verify(boolean expression, String label) {
        if (!expression) throw new AssertionError(label);
    }
}
