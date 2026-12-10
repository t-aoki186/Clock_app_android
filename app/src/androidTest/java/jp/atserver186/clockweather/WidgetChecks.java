package jp.atserver186.clockweather;

import android.app.Instrumentation;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.ComponentName;
import android.os.Bundle;
import android.os.SystemClock;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Parcel;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.RemoteViews;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.concurrent.atomic.AtomicReference;
import java.io.File;
import java.io.FileOutputStream;

final class WidgetChecks {
    /** Optional isolated emulator check with adb shell appwidget grantbind. */
    static void bind(Instrumentation test, Context context) throws Throwable {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        AppWidgetHost host = new AppWidgetHost(context, 1837);
        Class<?>[] kinds = {ClockWidgets.Clock.class, ClockWidgets.Weather.class,
                ClockWidgets.Combined.class, ClockWidgets.Shape.class};
        AppWidgetHostView[] views = new AppWidgetHostView[kinds.length];
        android.content.SharedPreferences prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
        SettingsStore settings = new SettingsStore(context);
        boolean hadFont = prefs.contains("widget_nunito_800"), oldFont = settings.widgetExtraBold();
        boolean hadClock = prefs.contains("widget_clock_nunito_800"), oldClock = settings.widgetClockExtraBold();
        boolean hadSeconds = prefs.contains("seconds"), oldSeconds = settings.showSeconds();
        try {
            settings.setWidgetExtraBold(false);
            settings.setWidgetClockExtraBold(true);
            settings.setShowSeconds(true);
            host.startListening();
            for (int i = 0; i < kinds.length; i++) {
                int id = host.allocateAppWidgetId();
                Bundle options = new Bundle();
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 290);
                options.putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 140);
                if (!manager.bindAppWidgetIdIfAllowed(id, new ComponentName(context, kinds[i]), options)) {
                    throw new AssertionError("Widget test host requires bind permission");
                }
                int index = i;
                test.runOnMainSync(() -> views[index] = host.createView(context, id, manager.getAppWidgetInfo(id)));
            }
            long deadline = SystemClock.elapsedRealtime() + 15000;
            boolean[] ready = {false};
            String[] firstSecond = {null};
            do {
                test.runOnMainSync(() -> {
                    ImageView weather = views[1].findViewById(R.id.widget_weather_image);
                    ImageView shape = views[3].findViewById(R.id.widget_shape_background);
                    boolean legacy = LegacyWidgetClock.enabled(settings);
                    int time = legacy ? R.id.widget_bitmap_time : R.id.widget_time;
                    ready[0] = views[0].findViewById(time) != null
                            && views[0].findViewById(R.id.widget_root) != null
                            && weather != null && weather.getDrawable() != null
                            && views[2].findViewById(time) != null
                            && shape != null && shape.getDrawable() != null;
                    if (ready[0] && legacy) {
                        View seconds = views[0].findViewById(R.id.widget_bitmap_seconds);
                        String value = seconds.getContentDescription().toString();
                        if (firstSecond[0] == null) firstSecond[0] = value;
                        ready[0] = !value.equals(firstSecond[0]);
                    } else if (ready[0]) {
                        TextClock clock = views[0].findViewById(R.id.widget_time);
                        android.graphics.Paint probe = new android.graphics.Paint(clock.getPaint());
                        float actual = probe.measureText("Wg2850");
                        probe.setTypeface(androidx.core.content.res.ResourcesCompat.getFont(context, R.font.nunito_extrabold));
                        ready[0] = Math.abs(actual - probe.measureText("Wg2850")) < .05f;
                    }
                });
                if (ready[0]) return;
                SystemClock.sleep(200);
            } while (SystemClock.elapsedRealtime() < deadline);
            throw new AssertionError("Launcher did not receive all four widget layouts");
        } finally {
            host.stopListening();
            host.deleteHost();
            android.content.SharedPreferences.Editor restore = prefs.edit();
            if (hadFont) restore.putBoolean("widget_nunito_800", oldFont); else restore.remove("widget_nunito_800");
            if (hadClock) restore.putBoolean("widget_clock_nunito_800", oldClock); else restore.remove("widget_clock_nunito_800");
            if (hadSeconds) restore.putBoolean("seconds", oldSeconds); else restore.remove("seconds");
            restore.commit();
            test.runOnMainSync(() -> ClockWidgets.refreshAll(context));
        }
    }

    static void run(Instrumentation test, Context context, boolean capture) throws Throwable {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        test.runOnMainSync(() -> {
            try {
                SettingsStore settings = new SettingsStore(context);
                checkTemperatureFonts(context);
                int count = 0;
                for (AppWidgetProviderInfo info : AppWidgetManager.getInstance(context).getInstalledProviders()) {
                    if (info.provider.getPackageName().equals(context.getPackageName())) count++;
                }
                if (count != 4) throw new AssertionError("Widget picker count: " + count);
                WeatherSnapshot snow = WeatherSnapshot.mock(WeatherKind.SNOW, false, "Asia/Tokyo", 0);
                for (Class<?> type : new Class<?>[]{ClockWidgets.Clock.class, ClockWidgets.Weather.class,
                        ClockWidgets.Combined.class, ClockWidgets.Shape.class}) {
                    int width = type == ClockWidgets.Combined.class ? 310 : type == ClockWidgets.Shape.class ? 138 : 205;
                    int height = type == ClockWidgets.Clock.class ? 100 : 138;
                    for (WeatherSnapshot data : new WeatherSnapshot[]{null, snow}) {
                        RemoteViews views = ClockWidgets.render(context, type, settings, Region.DEFAULT, data, width, height);
                        Parcel parcel = Parcel.obtain();
                        View root;
                        try {
                            views.writeToParcel(parcel, 0);
                            parcel.setDataPosition(0);
                            root = RemoteViews.CREATOR.createFromParcel(parcel).apply(context, new FrameLayout(context));
                        } finally {
                            parcel.recycle();
                        }
                        if ((type == ClockWidgets.Clock.class || type == ClockWidgets.Combined.class)
                                && !LegacyWidgetClock.enabled(settings)) {
                            TextClock clock = root.findViewById(R.id.widget_time);
                            if (clock == null || !clock.getFormat24Hour().toString().contains(":")) throw new AssertionError("Clock");
                        }
                        if (type == ClockWidgets.Weather.class || type == ClockWidgets.Combined.class) {
                            ImageView image = root.findViewById(R.id.widget_weather_image);
                            if (image.getDrawable() == null || image.getContentDescription().length() == 0) throw new AssertionError("Weather");
                        }
                        if (type == ClockWidgets.Shape.class) {
                            ImageView condition = root.findViewById(R.id.widget_condition);
                            if (!context.getString(data == null ? R.string.weather_unknown : data.conditionRes())
                                    .contentEquals(condition.getContentDescription())) throw new AssertionError("Shape");
                        } else if (root.getBackground() != null) throw new AssertionError("Transparent background");
                        if (capture && data != null) savePreview(context, type, root, width, height);
                    }
                }
            } catch (Throwable problem) { failure.set(problem); }
        });
        if (failure.get() != null) throw failure.get();
    }

    private static void checkTemperatureFonts(Context context) {
        android.content.SharedPreferences prefs = context.getSharedPreferences("widget-font-check", Context.MODE_PRIVATE);
        Context isolated = new android.content.ContextWrapper(context) {
            @Override public android.content.SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
        };
        SettingsStore settings = new SettingsStore(isolated);
        try {
            TextView clock = new TextView(context), temperature = new TextView(context);
            ClockFont.install(clock);
            for (boolean bold : new boolean[]{true, false}) {
                settings.setUseBoldFont(bold);
                ClockFont.apply(clock, settings, false);
                ClockFont.temperature(temperature, settings, false);
                if (!clock.getTypeface().equals(temperature.getTypeface())) throw new AssertionError("Temperature font sync");
            }
            settings.setWidgetExtraBold(true);
            ClockFont.temperature(temperature, new SettingsStore(isolated), true);
            android.graphics.Typeface expected = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.nunito_extrabold);
            if (!expected.equals(temperature.getTypeface())) throw new AssertionError("Widget temperature font");
            ClockFont.temperature(temperature, settings, false);
            if (!clock.getTypeface().equals(temperature.getTypeface())) throw new AssertionError("Independent widget font");
        } finally { prefs.edit().clear().commit(); }
    }

    private static void savePreview(Context context, Class<?> type, View root, int widthDp, int heightDp) throws Exception {
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(widthDp * density);
        int height = Math.round(heightDp * density);
        TextClock time = root.findViewById(R.id.widget_time);
        if (time != null) {
            time.setText("14:28");
            ((TextClock) root.findViewById(R.id.widget_date)).setText("2026年12月9日 水曜日");
        }
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
        Bitmap preview = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(preview));
        File output = new File(context.getCacheDir(), "widget_" + type.getSimpleName().toLowerCase(java.util.Locale.ROOT) + ".png");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            preview.compress(Bitmap.CompressFormat.PNG, 100, stream);
        } finally { preview.recycle(); }
    }
}
