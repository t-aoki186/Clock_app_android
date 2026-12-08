package jp.atserver186.clockweather;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

public final class ClockFormatsChecks {
    public static void main(String[] args) throws Exception {
        SimpleDateFormat utc = ClockFormats.formatter("yyyy-MM-dd HH:mm:ss", Locale.ROOT, TimeZone.getTimeZone("UTC"));
        TimeZone ny = TimeZone.getTimeZone("America/New_York");
        ClockFormats eastern = new ClockFormats(Locale.JAPAN, "M月d日 EEEE", ny, true);
        long springBefore = utc.parse("2026-03-08 06:59:59").getTime();
        long springAfter = utc.parse("2026-03-08 07:00:00").getTime();
        equal("01:59", eastern.time(springBefore));
        equal("03:00", eastern.time(springAfter));
        equal("59", eastern.seconds(springBefore));
        equal("3月8日 日曜日", eastern.date(springAfter));
        equal("01:30", eastern.time(utc.parse("2026-11-01 05:30:00").getTime()));
        equal("01:30", eastern.time(utc.parse("2026-11-01 06:30:00").getTime()));

        ClockFormats tokyo = new ClockFormats(Locale.JAPAN, "M月d日 EEEE", TimeZone.getTimeZone("Asia/Tokyo"), false);
        long midnight = utc.parse("2026-12-01 15:00:00").getTime();
        equal("12:00", tokyo.time(midnight));
        equal("午前", tokyo.period(midnight));
        equal("12月2日 水曜日", tokyo.date(midnight));
        equal("午後", tokyo.period(midnight + 12 * 3600_000));
        equal(999L, ClockFormats.nextTickDelay(1001, true));
        equal(60_000L, ClockFormats.nextTickDelay(60_000, false));
        equal(1L, ClockFormats.nextTickDelay(59_999, false));
        System.out.println("ClockFormats: 13 checks passed");
    }

    private static void equal(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }
}
