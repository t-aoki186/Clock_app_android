package jp.atserver186.clockweather;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.TimeZone;

final class ClockPanel extends LinearLayout {
    private final FittedClockText time;
    private final FittedClockText seconds;
    private final TextView period;
    private final FittedClockText date;
    private final Locale locale;
    private ClockFormats formats;
    private String zoneId;
    private boolean use24Hour;
    private boolean showSeconds;
    private boolean showDate;
    private long lastMinute = Long.MIN_VALUE;

    ClockPanel(Context context) {
        super(context);
        locale = Locale.forLanguageTag(context.getString(R.string.clock_locale_tag));
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setClipChildren(false);
        LinearLayout digits = new LinearLayout(context);
        digits.setGravity(Gravity.CENTER);
        digits.setClipChildren(false);
        time = new FittedClockText(context, 4);
        digits.addView(time, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 1));
        LinearLayout suffix = new LinearLayout(context);
        suffix.setOrientation(VERTICAL);
        suffix.setGravity(Gravity.CENTER);
        LayoutParams suffixParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        suffixParams.leftMargin = DashboardStyle.dp(context, 10);
        digits.addView(suffix, suffixParams);
        seconds = new FittedClockText(context, 2);
        suffix.addView(seconds, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        period = DashboardStyle.text(context, 13, DashboardStyle.MEDIUM);
        period.setGravity(Gravity.CENTER);
        suffix.addView(period);
        addView(digits, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        date = new FittedClockText(context, 0);
        LayoutParams dateParams = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        dateParams.topMargin = DashboardStyle.dp(context, 12);
        addView(date, dateParams);
    }

    void configure(TimeZone zone, boolean hours24, boolean withSeconds, boolean withDate) {
        if (formats == null || hours24 != use24Hour || !zone.getID().equals(zoneId)) {
            formats = new ClockFormats(locale, getContext().getString(R.string.clock_date_pattern),
                    zone, hours24);
            zoneId = zone.getID();
        }
        use24Hour = hours24;
        showSeconds = withSeconds;
        showDate = withDate;
        lastMinute = Long.MIN_VALUE;
        seconds.setVisibility(withSeconds ? VISIBLE : GONE);
        period.setVisibility(hours24 ? GONE : VISIBLE);
        ((View) period.getParent()).setVisibility(hours24 && !withSeconds ? GONE : VISIBLE);
        date.setVisibility(withDate ? VISIBLE : GONE);
    }

    void setColors(int foreground, int secondary, int accent) {
        time.setTextColor(foreground);
        date.setTextColor(secondary);
        period.setTextColor(secondary);
        seconds.setTextColor(accent);
    }

    void applyFonts(SettingsStore settings) {
        ClockFont.apply(time, settings, false);
        ClockFont.apply(seconds, settings, false);
        ClockFont.apply(date, settings, true);
    }

    void tick(long millis) {
        if (formats == null) return;
        if (showSeconds) DashboardStyle.updateText(seconds, formats.seconds(millis));
        long minute = millis / 60000L;
        if (lastMinute != minute) {
            lastMinute = minute;
            DashboardStyle.updateText(time, formats.time(millis));
            if (showDate) DashboardStyle.updateText(date, formats.date(millis));
            if (!use24Hour) DashboardStyle.updateText(period, formats.period(millis));
        }
    }

    void fit(int widthPx, boolean sideBySide) {
        float density = getResources().getDisplayMetrics().density;
        float scale = getResources().getConfiguration().fontScale;
        time.maximum(Math.min(200 * density, widthPx * 0.47f));
        seconds.maximum(Math.min(25 * density * scale, widthPx * 0.11f));
        date.maximum(Math.min(24 * density * scale, widthPx * 0.075f));
    }
}
