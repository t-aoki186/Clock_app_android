package jp.atserver186.clockweather;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.util.Locale;

final class WeatherPanel extends LinearLayout {
    private final MaterialIcon locationPin;
    private final TextView regionName;
    private final TextView currentCondition;
    private final TextView temperature;
    private final TextView feelsLike;
    private final MaterialIcon weatherIcon;
    private final Metric high;
    private final Metric low;
    private final Metric rain;
    private final TextView updated;
    private final TextView source;
    private final TextView status;
    private final LinearLayout summary;
    private final LinearLayout metrics;
    private final LinearLayout foot;
    private final View divider;
    private final Locale locale;
    private final NumberFormat numbers;
    private WeatherKind kind = WeatherKind.UNKNOWN;

    WeatherPanel(Context context) {
        super(context);
        locale = Locale.forLanguageTag(context.getString(R.string.clock_locale_tag));
        numbers = NumberFormat.getIntegerInstance(locale);
        numbers.setGroupingUsed(false);
        setOrientation(VERTICAL);
        setPadding(dp(12), dp(10), dp(12), dp(4));

        LinearLayout place = new LinearLayout(context);
        place.setGravity(Gravity.CENTER_VERTICAL);
        locationPin = new MaterialIcon(context, R.drawable.ic_material_place, 0);
        place.addView(locationPin, new LayoutParams(dp(18), dp(18)));
        regionName = DashboardStyle.text(context, 14, DashboardStyle.MEDIUM);
        regionName.setLetterSpacing(0.04f);
        regionName.setMaxLines(2);
        regionName.setEllipsize(TextUtils.TruncateAt.END);
        LayoutParams placeParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1);
        placeParams.setMarginStart(dp(8));
        place.addView(regionName, placeParams);
        currentCondition = DashboardStyle.text(context, 13, DashboardStyle.REGULAR);
        place.addView(currentCondition);
        addView(place, row());

        summary = new LinearLayout(context);
        summary.setGravity(Gravity.CENTER_VERTICAL);
        weatherIcon = new MaterialIcon(context, R.drawable.ic_material_help_outline, 3);
        summary.addView(weatherIcon, new LayoutParams(0, dp(62), 0.42f));
        androidx.appcompat.widget.AppCompatTextView reading = new androidx.appcompat.widget.AppCompatTextView(context);
        reading.setGravity(Gravity.CENTER);
        reading.setMaxLines(1);
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                reading, 16, 84, 2, android.util.TypedValue.COMPLEX_UNIT_SP);
        temperature = reading;
        summary.addView(temperature, new LayoutParams(0, dp(82), 0.58f));
        LayoutParams summaryParams = row();
        summaryParams.topMargin = dp(2);
        summaryParams.bottomMargin = dp(3);
        addView(summary, summaryParams);

        divider = new View(context);
        addView(divider, new LayoutParams(LayoutParams.MATCH_PARENT, dp(1)));
        feelsLike = DashboardStyle.text(context, 16, DashboardStyle.MEDIUM);
        feelsLike.setGravity(Gravity.CENTER);
        feelsLike.setPadding(0, dp(6), 0, 0);
        addView(feelsLike, row());
        metrics = new LinearLayout(context);
        high = addMetric(R.string.dashboard_high);
        low = addMetric(R.string.dashboard_low);
        rain = addMetric(R.string.dashboard_rain);
        LayoutParams metricParams = row();
        metricParams.topMargin = dp(6);
        addView(metrics, metricParams);

        foot = new LinearLayout(context);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        updated = DashboardStyle.text(context, 11, DashboardStyle.REGULAR);
        updated.setPadding(0, dp(5), dp(3), dp(5));
        foot.addView(updated, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1));
        source = DashboardStyle.text(context, 11, DashboardStyle.MEDIUM);
        source.setText(R.string.dashboard_weather_source);
        source.setMinHeight(dp(48));
        source.setGravity(Gravity.CENTER);
        source.setPadding(dp(5), 0, dp(5), 0);
        source.setFocusable(true);
        source.setOnClickListener(v -> openProvider());
        foot.addView(source, new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT));
        addView(foot, row());
        status = DashboardStyle.text(context, 13, DashboardStyle.MEDIUM);
        status.setPadding(0, dp(8), 0, dp(8));
        status.setAccessibilityLiveRegion(ACCESSIBILITY_LIVE_REGION_POLITE);
        addView(status, row());
    }

    void applyFonts(SettingsStore settings, boolean widget) {
        if (widget && settings.widgetExtraBold()) {
            for (TextView label : new TextView[]{regionName, currentCondition, high.title, low.title, rain.title,
                    rain.value, updated, source, status}) ClockFont.widgetExtraBold(label);
        }
        for (TextView value : new TextView[]{temperature, feelsLike, high.value, low.value}) {
            ClockFont.temperature(value, settings, widget);
        }
    }

    private void openProvider() {
        try {
            getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://open-meteo.com/")));
        } catch (android.content.ActivityNotFoundException ignored) {
            // The attribution remains visible on devices without a browser.
        }
    }

    private Metric addMetric(int labelId) {
        Metric metric = new Metric(getContext(), labelId);
        metrics.addView(metric, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1));
        return metric;
    }

    void update(Region region, WeatherSnapshot snapshot, boolean loading, boolean failed,
                boolean fahrenheit, boolean daylight, boolean demo) {
        regionName.setText(region == Region.DEFAULT ? getContext().getString(R.string.dashboard_default_region) : region.name);
        kind = snapshot == null ? WeatherKind.UNKNOWN : snapshot.kind;
        setDaylight(daylight);
        int valueState = snapshot == null ? GONE : VISIBLE;
        summary.setVisibility(valueState);
        currentCondition.setVisibility(valueState);
        feelsLike.setVisibility(valueState);
        divider.setVisibility(valueState);
        metrics.setVisibility(valueState);
        foot.setVisibility(valueState);
        if (snapshot != null) {
            currentCondition.setText(snapshot.conditionRes());
            String number = numericTemperature(snapshot.temperatureC, fahrenheit);
            String unit = unit(fahrenheit);
            SpannableString reading = new SpannableString(number + unit);
            reading.setSpan(new RelativeSizeSpan(0.46f), number.length(), reading.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            temperature.setText(reading);
            temperature.setContentDescription(getContext().getString(R.string.dashboard_temperature_accessible,
                    number, unit));
            high.setValue(degrees(snapshot.highC, fahrenheit));
            feelsLike.setText(getContext().getString(R.string.dashboard_feels_like, degrees(snapshot.apparentC, fahrenheit)));
            low.setValue(degrees(snapshot.lowC, fahrenheit));
            rain.setValue(snapshot.precipitation < 0 ? getContext().getString(R.string.dashboard_unavailable)
                    : getContext().getString(R.string.dashboard_percentage, numbers.format(snapshot.precipitation)));
            String stamp = ClockFormats.formatter("M/d HH:mm", locale, snapshot.localZone()).format(snapshot.fetchedAt);
            updated.setText(demo ? getContext().getString(R.string.dashboard_demo)
                    : getContext().getString(R.string.dashboard_updated, stamp));
            source.setVisibility(demo ? GONE : VISIBLE);
        }
        int statusId = 0;
        if (loading) statusId = R.string.dashboard_weather_loading;
        else if (failed) statusId = snapshot == null ? R.string.dashboard_weather_error : R.string.dashboard_weather_cached;
        else if (snapshot == null) statusId = R.string.dashboard_weather_empty;
        status.setVisibility(statusId == 0 ? GONE : VISIBLE);
        if (statusId != 0) status.setText(statusId);
    }

    void setDaylight(boolean daylight) {
        weatherIcon.setIcon(iconFor(kind, daylight));
    }

    static int iconFor(WeatherKind kind, boolean daylight) {
        switch (kind) {
            case CLEAR: return daylight ? R.drawable.ic_material_wb_sunny : R.drawable.ic_material_dark_mode;
            case CLOUD: return R.drawable.ic_weather_cloud_outline;
            case RAIN: return R.drawable.ic_material_umbrella;
            case SNOW: return R.drawable.ic_material_ac_unit;
            case FOG: return R.drawable.ic_material_dehaze;
            case THUNDER: return R.drawable.ic_material_thunderstorm;
            default: return R.drawable.ic_material_help_outline;
        }
    }

    void setColors(int foreground, int secondary) {
        locationPin.setColorFilter(secondary);
        weatherIcon.setColorFilter(foreground);
        feelsLike.setTextColor(foreground);
        regionName.setTextColor(secondary);
        currentCondition.setTextColor(foreground);
        temperature.setTextColor(foreground);
        updated.setTextColor(secondary);
        source.setTextColor(secondary);
        source.setBackground(DashboardStyle.button(getContext(), 0, secondary, 12));
        divider.setBackgroundColor(secondary);
        status.setTextColor(secondary);
        high.setColors(foreground, secondary);
        low.setColors(foreground, secondary);
        rain.setColors(foreground, secondary);
    }

    private String degrees(double value, boolean fahrenheit) {
        return Double.isNaN(value) ? getContext().getString(R.string.dashboard_unavailable)
                : numericTemperature(value, fahrenheit) + unit(fahrenheit);
    }

    private String numericTemperature(double value, boolean fahrenheit) {
        if (Double.isNaN(value)) return getContext().getString(R.string.dashboard_unavailable);
        return numbers.format(Math.round(fahrenheit ? value * 1.8 + 32 : value));
    }

    private String unit(boolean fahrenheit) {
        return getContext().getString(fahrenheit ? R.string.dashboard_unit_fahrenheit : R.string.dashboard_unit_celsius);
    }

    private int dp(int value) { return DashboardStyle.dp(getContext(), value); }

    private static LayoutParams row() {
        return new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
    }

    private static final class Metric extends LinearLayout {
        private final TextView title;
        private final TextView value;

        Metric(Context context, int labelId) {
            super(context);
            setGravity(Gravity.CENTER);
            title = DashboardStyle.text(context, 12, DashboardStyle.REGULAR);
            title.setText(labelId);
            addView(title);
            value = DashboardStyle.text(context, 15, DashboardStyle.MEDIUM);
            value.setPaddingRelative(DashboardStyle.dp(context, 3), 0, 0, 0);
            addView(value);
        }

        void setValue(String valueText) { value.setText(valueText); }

        @Override protected void onMeasure(int width, int height) {
            float needed = title.getPaint().measureText(title.getText().toString())
                    + value.getPaint().measureText(value.getText().toString()) + value.getPaddingStart() + 2;
            setOrientation(needed > MeasureSpec.getSize(width) ? VERTICAL : HORIZONTAL);
            super.onMeasure(width, height);
        }

        void setColors(int foreground, int secondary) {
            title.setTextColor(secondary);
            value.setTextColor(foreground);
        }
    }
}
