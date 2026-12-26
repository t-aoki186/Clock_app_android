package jp.atserver186.clockweather;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.TimeZone;

final class ClockPanel extends LinearLayout {
    private final LinearLayout digits;
    private final LinearLayout suffix;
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
    private boolean slanted;
    private long lastMinute = Long.MIN_VALUE;

    ClockPanel(Context context) {
        super(context);
        locale = Locale.forLanguageTag(context.getString(R.string.clock_locale_tag));
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER);
        setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        setClipChildren(false);
        digits = new LinearLayout(context);
        digits.setClipChildren(false);
        time = new FittedClockText(context, 4);
        digits.addView(time, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, 1));
        seconds = new FittedClockText(context, 2);
        period = DashboardStyle.text(context, 13, DashboardStyle.MEDIUM);
        period.setGravity(Gravity.CENTER);
        suffix = new LinearLayout(context) {
            @Override public int getBaseline() {
                if (!showSeconds) return super.getBaseline();
                return seconds.getBaseline() + (use24Hour ? 0 : period.getMeasuredHeight());
            }
        };
        suffix.setOrientation(VERTICAL);
        suffix.setGravity(Gravity.CENTER_HORIZONTAL);
        LayoutParams suffixParams = new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        digits.addView(suffix, suffixParams);
        suffix.addView(period);
        suffix.addView(seconds, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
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
        // Horizontal LinearLayout aligns top-gravity children on their text baselines.
        digits.setGravity(withSeconds ? Gravity.TOP | Gravity.CENTER_HORIZONTAL : Gravity.CENTER);
        ((LayoutParams) suffix.getLayoutParams()).leftMargin = withSeconds
                ? getResources().getDimensionPixelSize(R.dimen.clock_seconds_gap) : DashboardStyle.dp(getContext(), 10);
        seconds.setVisibility(withSeconds ? VISIBLE : GONE);
        period.setVisibility(hours24 ? GONE : VISIBLE);
        suffix.setVisibility(hours24 && !withSeconds ? GONE : VISIBLE);
        date.setVisibility(withDate ? VISIBLE : GONE);
    }

    void setColors(int foreground, int secondary, int secondsColor) {
        time.setTextColor(foreground);
        date.setTextColor(secondary);
        period.setTextColor(secondary);
        seconds.setTextColor(secondsColor);
    }

    void applyFonts(SettingsStore settings) {
        ClockFont.apply(time, settings, false);
        ClockFont.apply(seconds, settings, false);
        ClockFont.apply(date, settings, true);
        slanted = ClockFont.VARIABLE && !settings.useBoldFont()
                && settings.fontValue(false, ClockFont.SLANT) != 0;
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
        float size = Math.min(200 * density, widthPx * 0.47f);
        time.clockSpacing(showSeconds, slanted);
        if (showSeconds) {
            seconds.clockSpacing(true, slanted);
            // Fit both fields together so wide fonts and narrow displays keep the same ratio.
            float available = widthPx - ((LayoutParams) suffix.getLayoutParams()).leftMargin - 2;
            float timeWidth = time.idealWidth(size);
            float secondsWidth = seconds.idealWidth(size * DashboardStyle.SECONDS_RATIO);
            float fit = available / (timeWidth + secondsWidth);
            if (!use24Hour) {
                float periodWidth = period.getPaint().measureText(period.getText().toString());
                fit = Math.min(fit, (available - periodWidth) / timeWidth);
            }
            size = Math.max(1, size * Math.min(1, fit));
            seconds.maximum(size * DashboardStyle.SECONDS_RATIO);
        }
        time.maximum(size);
        date.maximum(Math.min(24 * density * scale, widthPx * 0.075f));
    }
}
