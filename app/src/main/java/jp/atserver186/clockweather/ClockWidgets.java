package jp.atserver186.clockweather;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RemoteViews;
import android.widget.TextView;
import androidx.graphics.shapes.CornerRounding;
import androidx.graphics.shapes.RoundedPolygon;
import androidx.graphics.shapes.ShapesKt;
import androidx.graphics.shapes.Shapes_androidKt;

/** Each provider is a separate entry in the launcher's widget picker. */
public abstract class ClockWidgets extends AppWidgetProvider {
    public static final class Combined extends ClockWidgets {}
    public static final class Clock extends ClockWidgets {}
    public static final class Weather extends ClockWidgets {}
    public static final class Shape extends ClockWidgets {}
    private static final Class<?>[] PROVIDERS = {Combined.class, Clock.class, Weather.class, Shape.class};

    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        update(context, manager, getClass(), ids);
        LegacyWidgetClock.schedule(context);
        if (getClass() != Clock.class) WidgetForecastJob.request(context);
    }

    @Override public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        onUpdate(context, manager, new int[]{id});
    }

    @Override public void onDisabled(Context context) {
        LegacyWidgetClock.schedule(context);
        if (!hasWeather(context)) WidgetForecastJob.cancel(context);
    }

    static boolean hasWeather(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> type : PROVIDERS) {
            if (type != Clock.class && manager.getAppWidgetIds(new ComponentName(context, type)).length > 0) return true;
        }
        return false;
    }

    static void refreshAll(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        for (Class<?> type : PROVIDERS) {
            int[] ids = manager.getAppWidgetIds(new ComponentName(context, type));
            if (ids.length > 0) update(context, manager, type, ids);
        }
        LegacyWidgetClock.schedule(context);
    }

    static void refreshCombined(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, Combined.class));
        if (ids.length > 0) update(context, manager, Combined.class, ids);
    }

    // RemoteViews cannot change layout_weight. XML weights still track the launcher's actual
    // width after rotation or resizing, even on API 21 where the host only reports size ranges.
    private static final int[] SPLITS = {
            R.layout.widget_dashboard_30, R.layout.widget_dashboard_35, R.layout.widget_dashboard_40,
            R.layout.widget_dashboard_45, R.layout.widget_dashboard_50, R.layout.widget_dashboard,
            R.layout.widget_dashboard_60, R.layout.widget_dashboard_65, R.layout.widget_dashboard_70
    };

    static int dashboardLayout(int clockPercent) {
        return SPLITS[(clockPercent - PanelRatio.MIN) / PanelRatio.STEP];
    }

    static void update(Context context, AppWidgetManager manager, Class<?> type, int[] ids) {
        SettingsStore settings = new SettingsStore(context);
        Region region = settings.region();
        WeatherSnapshot data = type == Clock.class ? null : new WeatherCache(context).get(region);
        for (int id : ids) {
            Bundle sizes = manager.getAppWidgetOptions(id);
            int minWidth = type == Combined.class ? 290 : type == Shape.class ? 105 : 150;
            int minHeight = type == Clock.class ? 78 : 115;
            int width = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, minWidth);
            int height = sizes.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, minHeight);
            RemoteViews views = render(context, type, settings, region, data,
                    width > 0 ? width : minWidth, height > 0 ? height : minHeight);
            manager.updateAppWidget(id, views);
        }
    }

    static RemoteViews render(Context context, Class<?> type, SettingsStore settings, Region region,
                              WeatherSnapshot data, int width, int height) {
        RemoteViews views;
        boolean day = data != null ? data.isDay(System.currentTimeMillis())
                : WeatherSnapshot.isLocalDay(region.zoneId == null ? settings.clockZone().getID() : region.zoneId,
                        System.currentTimeMillis());
        if (type == Shape.class) {
            views = new RemoteViews(context.getPackageName(), R.layout.widget_shape);
            int ink = day ? 0xff003544 : 0xffedf0ff;
            views.setImageViewBitmap(R.id.widget_shape_background, shapeBackground(day));
            views.setImageViewResource(R.id.widget_symbol, WeatherPanel.iconFor(data == null ? WeatherKind.UNKNOWN : data.kind, day));
            views.setInt(R.id.widget_symbol, "setColorFilter", ink);
            String reading = context.getString(R.string.dashboard_unavailable);
            if (data != null) {
                boolean f = settings.fahrenheit();
                reading = Math.round(f ? data.temperatureC * 1.8 + 32 : data.temperatureC)
                        + context.getString(f ? R.string.dashboard_unit_fahrenheit : R.string.dashboard_unit_celsius);
            }
            WidgetText.set(views, R.id.widget_degrees, context, reading,
                    Math.max(18, Math.min(48, Math.min(width * .32f, height * .3f))), width * .85f, ink, settings, WidgetText.Role.TEMPERATURE);
            WidgetText.set(views, R.id.widget_condition, context,
                    context.getString(data == null ? R.string.weather_unknown : data.conditionRes()),
                    13, width * .85f, ink, settings, WidgetText.Role.WEATHER);
            WidgetText.set(views, R.id.widget_credit, context, context.getString(R.string.dashboard_weather_source),
                    11, width * .85f, ink, settings, WidgetText.Role.WEATHER);
        } else {
            WeatherImage weather = type == Clock.class ? null : drawWeather(context, settings, region, data, day);
            views = dashboard(context, type, settings, weather, width, height);
        }
        Intent open = new Intent(context, WidgetLaunchActivity.class);
        int flags = android.os.Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        views.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(context, 0, open, flags));
        return views;
    }

    static RemoteViews dashboard(Context context, Class<?> type, SettingsStore settings, WeatherImage weather,
                                 int width, int height) {
        int percent = type == Combined.class ? settings.clockPercent(PanelRatio.WIDGET) : PanelRatio.DEFAULT;
        RemoteViews views = new RemoteViews(context.getPackageName(), dashboardLayout(percent));
        if (type != Weather.class) {
            views.removeAllViews(R.id.widget_clock_slot);
            views.addView(R.id.widget_clock_slot, clock(context, settings,
                    type == Combined.class ? width * percent / 100f : width, height));
        } else views.setViewVisibility(R.id.widget_clock_slot, View.GONE);
        if (weather != null) {
            views.setImageViewBitmap(R.id.widget_weather_image, weather.bitmap);
            views.setContentDescription(R.id.widget_weather_image, weather.description);
        } else views.setViewVisibility(R.id.widget_weather_image, View.GONE);
        return views;
    }

    private static RemoteViews clock(Context context, SettingsStore settings, float width, int height) {
        if (LegacyWidgetClock.enabled(settings)) {
            RemoteViews face = new RemoteViews(context.getPackageName(), R.layout.widget_clock_raster);
            LegacyWidgetClock.draw(face, context, settings, width, height, System.currentTimeMillis(), false);
            return face;
        }
        RemoteViews face = new RemoteViews(context.getPackageName(), R.layout.widget_clock_normal);
        float timeWidth = width;
        float dateWidth = width;
        if (android.os.Build.VERSION.SDK_INT >= 35) {
            String axes = ClockFont.axes(settings, false);
            face.setString(R.id.widget_time, "setFontVariationSettings", axes);
            face.setString(R.id.widget_seconds, "setFontVariationSettings", axes);
            face.setString(R.id.widget_date, "setFontVariationSettings", ClockFont.axes(settings, true));
            timeWidth /= Math.max(1f, settings.fontValue(false, ClockFont.WIDTH) / 100f);
            dateWidth /= Math.max(1f, settings.fontValue(true, ClockFont.WIDTH) / 100f);
        }
        float size = clockSize(settings, timeWidth, height);
        String zone = settings.useDeviceZone() ? null : settings.zoneId();
        configureClock(face, R.id.widget_time, settings.use24Hour() ? "HH:mm" : "h:mm", zone, size);
        boolean seconds = settings.showSeconds();
        if (seconds) {
            configureClock(face, R.id.widget_seconds, "ss", zone, size * DashboardStyle.SECONDS_RATIO);
            face.setTextColor(R.id.widget_seconds, DashboardStyle.SECONDS_COLOR);
        }
        if (!settings.use24Hour()) {
            configureClock(face, seconds ? R.id.widget_period : R.id.widget_period_only, "a", zone,
                    Math.min(14, size * .23f));
        }
        configureClock(face, R.id.widget_date, context.getString(R.string.clock_date_pattern), zone,
                Math.min(24, Math.min(dateWidth / 15, height * .19f)));
        face.setViewVisibility(R.id.widget_seconds_column, seconds ? View.VISIBLE : View.GONE);
        face.setViewVisibility(R.id.widget_period, settings.use24Hour() ? View.GONE : View.VISIBLE);
        face.setViewVisibility(R.id.widget_period_only, !seconds && !settings.use24Hour() ? View.VISIBLE : View.GONE);
        face.setViewVisibility(R.id.widget_date, settings.showDate() ? View.VISIBLE : View.GONE);
        return face;
    }

    static float clockSize(SettingsStore settings, float width, int height) {
        return Math.max(12, Math.min(200, Math.min(width / (settings.showSeconds() || !settings.use24Hour()
                ? 3.4f : 2.95f), height * (settings.showDate() ? .58f : .8f))));
    }

    private static Bitmap shapeBackground(boolean day) {
        Bitmap bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888);
        // Material 3 Cookie 12: alternate two radii around twelve softly rounded lobes.
        RoundedPolygon cookie = ShapesKt.star(RoundedPolygon.Companion, 12, 1f, .8f, new CornerRounding(.5f, 0));
        Path path = Shapes_androidKt.toPath(cookie);
        RectF bounds = new RectF();
        path.computeBounds(bounds, true);
        Canvas canvas = new Canvas(bitmap);
        canvas.translate(1, 1);
        canvas.scale(254f / bounds.width(), 254f / bounds.height());
        canvas.translate(-bounds.left, -bounds.top);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(day ? 0xffc1edff : 0xff354167);
        canvas.drawPath(path, paint);
        return bitmap;
    }

    private static void configureClock(RemoteViews face, int id, String pattern, String zone, float size) {
        face.setCharSequence(id, "setFormat12Hour", pattern);
        face.setCharSequence(id, "setFormat24Hour", pattern);
        face.setString(id, "setTimeZone", zone);
        face.setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_DIP, size);
    }

    static final class WeatherImage {
        final Bitmap bitmap;
        final String description;

        WeatherImage(Bitmap bitmap, String description) {
            this.bitmap = bitmap;
            this.description = description;
        }
    }

    static WeatherImage drawWeather(Context context, SettingsStore settings, Region region,
                                    WeatherSnapshot data, boolean day) {
        // A launcher cannot inflate WeatherPanel. Draw the same panel on transparent pixels,
        // at a bounded resolution independent of the launcher's density and Binder limit.
        Configuration config = new Configuration(context.getResources().getConfiguration());
        config.densityDpi = 160;
        Context themed = new ContextThemeWrapper(context.createConfigurationContext(config), R.style.AppTheme);
        WeatherPanel panel = new WeatherPanel(themed);
        panel.applyFonts(settings, true);
        panel.setColors(0xfff5f4fe, 0xffdce4f9);
        panel.update(region, data, false, false, settings.fahrenheit(), day, data != null && data.isSample());
        panel.measure(View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        panel.layout(0, 0, 320, panel.getMeasuredHeight());
        float scale = Math.min(1.5f, 480f / Math.max(panel.getWidth(), panel.getHeight()));
        Bitmap bitmap = Bitmap.createBitmap(Math.round(320 * scale), Math.max(1, Math.round(panel.getHeight() * scale)),
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(scale, scale);
        panel.draw(canvas);
        StringBuilder description = new StringBuilder();
        collectLabels(panel, description);
        return new WeatherImage(bitmap, description.toString().trim());
    }

    private static void collectLabels(View view, StringBuilder result) {
        if (view.getVisibility() != View.VISIBLE) return;
        if (view instanceof TextView) result.append(((TextView) view).getText()).append(' ');
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) collectLabels(group.getChildAt(i), result);
        }
    }
}
