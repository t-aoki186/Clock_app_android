package jp.atserver186.clockweather;

import java.util.SimpleTimeZone;
import java.util.TimeZone;

public final class WeatherSnapshot {
    private static final long DAY_MILLIS = 86_400_000L;
    private static final int HOUR_MILLIS = 3_600_000;

    public final WeatherKind kind;
    public final double temperatureC;
    public final double apparentC;
    public final double highC;
    public final double lowC;
    public final int precipitation;
    public final long fetchedAt;
    public final String zoneId;
    private final int code;
    private final TimeZone placeZone;
    private final SolarTimes[] solarTimes;
    private final Boolean mockDay;

    WeatherSnapshot(int code, double temperatureC, double apparentC, double highC, double lowC, int precipitation,
                    long fetchedAt, String zoneId, int offsetSeconds,
                    SolarTimes[] solarTimes, Boolean mockDay) {
        this.kind = WeatherKind.fromWmo(code);
        this.code = code;
        this.temperatureC = temperatureC;
        this.apparentC = apparentC;
        this.highC = highC;
        this.lowC = lowC;
        this.precipitation = precipitation;
        this.fetchedAt = fetchedAt;
        this.zoneId = zoneId;
        TimeZone localZone = fromId(zoneId);
        this.placeZone = localZone != null ? localZone
                : new SimpleTimeZone(offsetSeconds * 1000, "forecast-offset");
        this.solarTimes = solarTimes;
        this.mockDay = mockDay;
    }

    public int conditionRes() {
        switch (code) {
            case 1: return R.string.weather_mostly_clear;
            case 2: return R.string.weather_partly_cloudy;
            case 48: return R.string.weather_freezing_fog;
            case 51: case 53: case 55: return R.string.weather_drizzle;
            case 56: case 57: case 66: case 67: return R.string.weather_freezing_rain;
            case 80: case 81: case 82: return R.string.weather_showers;
            case 85: case 86: return R.string.weather_snow_showers;
            case 96: case 99: return R.string.weather_thunder_hail;
            default: return kind.labelRes();
        }
    }

    boolean isSample() { return mockDay != null; }

    public boolean isDay(long millis) {
        if (mockDay != null) return mockDay;
        long localMillis = millis + placeZone.getOffset(millis);
        long today = localDay(localMillis);
        for (SolarTimes times : solarTimes) {
            if (times.localDay == today && times.sunrise < times.sunset) {
                return millis >= times.sunrise && millis < times.sunset;
            }
        }
        return isDayByHour(localMillis);
    }

    public TimeZone localZone() {
        return (TimeZone) placeZone.clone();
    }

    static boolean daylight(WeatherSnapshot forecast, Region region, long millis) {
        if (forecast != null) return forecast.isDay(millis);
        if (region.zoneId != null) return isLocalDay(region.zoneId, millis);
        return isDayByHour(millis + Math.round(region.longitude * 4) * 60_000L);
    }

    public static boolean isLocalDay(String zoneId, long millis) {
        TimeZone timeZone = fromId(zoneId);
        if (timeZone == null) timeZone = TimeZone.getDefault();
        return isDayByHour(millis + timeZone.getOffset(millis));
    }

    private static boolean isDayByHour(long localMillis) {
        long dayMillis = localMillis - localDay(localMillis) * DAY_MILLIS;
        return dayMillis >= 6L * HOUR_MILLIS && dayMillis < 18L * HOUR_MILLIS;
    }

    static long localDay(long localMillis) {
        long day = localMillis / DAY_MILLIS;
        return localMillis % DAY_MILLIS < 0 ? day - 1 : day;
    }

    private static TimeZone fromId(String zoneId) {
        if (zoneId == null) return null;
        TimeZone zone = TimeZone.getTimeZone(zoneId);
        return "GMT".equals(zone.getID()) && !"GMT".equals(zoneId) ? null : zone;
    }

    static WeatherSnapshot mock(WeatherKind kind, Boolean day, String zoneId, long millis) {
        int precipitation = kind == WeatherKind.RAIN || kind == WeatherKind.SNOW
                || kind == WeatherKind.THUNDER ? 80 : 10;
        return new WeatherSnapshot(kind.exampleCode, 19.6, 18.3, 22.2, 13.4, precipitation,
                millis, zoneId, TimeZone.getDefault().getOffset(millis) / 1000,
                new SolarTimes[0], day);
    }

    static final class SolarTimes {
        final long localDay;
        final long sunrise;
        final long sunset;

        SolarTimes(long localDay, long sunrise, long sunset) {
            this.localDay = localDay;
            this.sunrise = sunrise;
            this.sunset = sunset;
        }
    }
}
