package jp.soradokei.clock;

import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.TimeZone;

final class ClockPanel extends LinearLayout {
    private final TextView time;
    private final TextView seconds;
    private final TextView period;
    private final TextView date;
    private final Locale locale;
    private ClockFormats formats;
    private String zoneId;
    private boolean use24Hour;
    private boolean showSeconds;
    private boolean showDate;
    private float clockSize;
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
        time = DashboardStyle.text(context, 100, Typeface.create("sans-serif-light", Typeface.NORMAL));
        time.setLetterSpacing(-0.066f);
        time.setGravity(Gravity.CENTER);
        time.setSingleLine(true);
        time.setTextDirection(View.TEXT_DIRECTION_LTR);
        digits.addView(time, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        LinearLayout suffix = new LinearLayout(context);
        suffix.setOrientation(VERTICAL);
        suffix.setGravity(Gravity.CENTER);
        LayoutParams suffixParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        suffixParams.leftMargin = DashboardStyle.dp(context, 10);
        digits.addView(suffix, suffixParams);
        seconds = DashboardStyle.text(context, 24, DashboardStyle.MEDIUM);
        seconds.setGravity(Gravity.CENTER);
        // Hold the same width for 00 through 59 even on fonts with proportional figures.
        int suffixWidth = DashboardStyle.dp(context, 43 * Math.min(1.55f,
                getResources().getConfiguration().fontScale));
        suffix.addView(seconds, new LayoutParams(suffixWidth, LayoutParams.WRAP_CONTENT));
        period = DashboardStyle.text(context, 13, DashboardStyle.MEDIUM);
        period.setGravity(Gravity.CENTER);
        suffix.addView(period);
        addView(digits);
        date = DashboardStyle.text(context, 17, DashboardStyle.MEDIUM);
        date.setLetterSpacing(0.075f);
        date.setGravity(Gravity.CENTER);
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
        float width = widthPx / density;
        float scale = Math.min(1.35f, getResources().getConfiguration().fontScale);
        float allowance = (showSeconds || !use24Hour) ? 65 * scale : 20;
        float size = Math.max(25, Math.min(sideBySide ? 146 : 174, (width - allowance) / 2.42f));
        if (clockSize != size) {
            clockSize = size;
            time.setTextSize(TypedValue.COMPLEX_UNIT_DIP, size);
        }
    }
}
