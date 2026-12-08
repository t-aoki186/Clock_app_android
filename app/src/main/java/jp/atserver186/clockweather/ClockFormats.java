package jp.atserver186.clockweather;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

/** Formats instants with the IANA rules provided by the platform. */
final class ClockFormats {
    private final SimpleDateFormat time;
    private final SimpleDateFormat seconds;
    private final SimpleDateFormat period;
    private final SimpleDateFormat date;

    ClockFormats(Locale locale, String datePattern, TimeZone zone, boolean use24Hour) {
        time = formatter(use24Hour ? "HH:mm" : "h:mm", locale, zone);
        seconds = formatter("ss", locale, zone);
        period = formatter("a", locale, zone);
        date = formatter(datePattern, locale, zone);
    }

    static SimpleDateFormat formatter(String pattern, Locale locale, TimeZone zone) {
        SimpleDateFormat format = new SimpleDateFormat(pattern, locale);
        format.setTimeZone(zone);
        return format;
    }

    String time(long now) { return time.format(now); }
    String seconds(long now) { return seconds.format(now); }
    String period(long now) { return period.format(now); }
    String date(long now) { return date.format(now); }

    static long nextTickDelay(long millis, boolean showSeconds) {
        long step = showSeconds ? 1000L : 60000L;
        return step - ((millis % step + step) % step);
    }
}
