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
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Parcel;
import android.view.View;
import android.view.ViewGroup;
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
        boolean hadClock = prefs.contains("widget_clock_nunito_800"), oldClock = settings.widgetClockBlack();
        boolean hadAppBold = prefs.contains("nunito_black"), oldAppBold = settings.useBoldFont();
        boolean hadSeconds = prefs.contains("seconds"), oldSeconds = settings.showSeconds();
        boolean hadSplit = prefs.contains(PanelRatio.WIDGET.key);
        int oldSplit = settings.clockPercent(PanelRatio.WIDGET);
        try {
            settings.setUseBoldFont(true);
            settings.setWidgetExtraBold(false);
            settings.setWidgetClockBlack(true);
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
            String[] firstSecond = {null, null};
            do {
                test.runOnMainSync(() -> {
                    ImageView weather = views[1].findViewById(R.id.widget_weather_image);
                    ImageView shape = views[3].findViewById(R.id.widget_shape_background);
                    ImageView clock = views[0].findViewById(R.id.widget_bitmap_time);
                    ImageView combinedClock = views[2].findViewById(R.id.widget_bitmap_time);
                    ready[0] = clock != null && clock.getDrawable() != null
                            && views[0].findViewById(R.id.widget_root) != null
                            && weather != null && weather.getDrawable() != null
                            && combinedClock != null && combinedClock.getDrawable() != null
                            && shape != null && shape.getDrawable() != null;
                    if (ready[0]) {
                        for (int i = 0; i < 2; i++) {
                            View seconds = views[i * 2].findViewById(R.id.widget_bitmap_seconds);
                            String value = seconds.getContentDescription().toString();
                            if (firstSecond[i] == null) firstSecond[i] = value;
                            ready[0] &= !value.equals(firstSecond[i]);
                        }
                    }
                });
                if (ready[0]) break;
                SystemClock.sleep(200);
            } while (SystemClock.elapsedRealtime() < deadline);
            if (!ready[0]) {
                StringBuilder detail = new StringBuilder();
                test.runOnMainSync(() -> {
                    for (AppWidgetHostView view : views) {
                        detail.append(" id=").append(view.getAppWidgetId());
                        for (int id : new int[]{R.id.widget_bitmap_time, R.id.widget_weather_image, R.id.widget_shape_background}) {
                            ImageView image = view.findViewById(id);
                            detail.append(image == null ? " absent" : image.getDrawable() == null ? " empty" : " drawn");
                        }
                    }
                    detail.append(" firstSeconds=").append(firstSecond[0]);
                });
                throw new AssertionError("Launcher did not receive ticking clocks and weather: " + detail);
            }

            // A settings change must resize already bound instances, including the ticking bitmap clock.
            int split = oldSplit == 35 ? 65 : 35;
            settings.setClockPercent(PanelRatio.WIDGET, split);
            test.runOnMainSync(() -> ClockWidgets.refreshCombined(context));
            deadline = SystemClock.elapsedRealtime() + 10000;
            do {
                test.runOnMainSync(() -> {
                    View clockSlot = views[2].findViewById(R.id.widget_clock_slot);
                    View weatherSlot = views[2].findViewById(R.id.widget_weather_image);
                    ready[0] = clockSlot != null && weatherSlot != null
                            && ((android.widget.LinearLayout.LayoutParams) clockSlot.getLayoutParams()).weight == split
                            && ((android.widget.LinearLayout.LayoutParams) weatherSlot.getLayoutParams()).weight == 100 - split;
                });
                if (ready[0]) break;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < deadline);
            if (!ready[0]) throw new AssertionError("Bound combined widget did not resize");

            // Switch the widget preference while the dashboard remains set to Black.
            settings.setWidgetClockBlack(false);
            settings.setWidgetExtraBold(true);
            test.runOnMainSync(() -> ClockWidgets.refreshAll(context));
            deadline = SystemClock.elapsedRealtime() + 10000;
            do {
                test.runOnMainSync(() -> ready[0] = views[0].findViewById(R.id.widget_time) instanceof TextClock
                        && views[2].findViewById(R.id.widget_time) instanceof TextClock);
                if (ready[0]) break;
                SystemClock.sleep(100);
            } while (SystemClock.elapsedRealtime() < deadline);
            if (!ready[0]) throw new AssertionError("Widget font override did not clear on both hosts");
            test.runOnMainSync(() -> WidgetForecastJob.request(context));
            android.app.job.JobScheduler jobs = (android.app.job.JobScheduler) context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (android.app.job.JobInfo job : jobs.getAllPendingJobs()) {
                if (job.getService().getClassName().equals(WidgetForecastJob.class.getName()) && job.isPersisted()) return;
            }
            throw new AssertionError("Missing persistent forecast update");
        } finally {
            host.stopListening();
            host.deleteHost();
            android.content.SharedPreferences.Editor restore = prefs.edit();
            if (hadSplit) restore.putInt(PanelRatio.WIDGET.key, oldSplit); else restore.remove(PanelRatio.WIDGET.key);
            if (hadFont) restore.putBoolean("widget_nunito_800", oldFont); else restore.remove("widget_nunito_800");
            if (hadClock) restore.putBoolean("widget_clock_nunito_800", oldClock); else restore.remove("widget_clock_nunito_800");
            if (hadAppBold) restore.putBoolean("nunito_black", oldAppBold); else restore.remove("nunito_black");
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
                checkFontsAndSeconds(context, capture);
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

    private static void checkFontsAndSeconds(Context context, boolean capture) throws Exception {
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
            settings.setZoneId("Asia/Tokyo");
            checkSplits(context, settings);
            for (boolean black : new boolean[]{false, true}) {
                settings.setWidgetClockBlack(black);
                for (boolean combined : new boolean[]{false, true}) {
                    for (boolean hours24 : new boolean[]{true, false}) {
                        settings.setUse24Hour(hours24);
                        for (boolean show : new boolean[]{true, false}) {
                            settings.setShowSeconds(show);
                            checkSeconds(context, settings, combined, capture);
                        }
                    }
                }
            }
        } finally { prefs.edit().clear().commit(); }
    }

    private static void checkSplits(Context context, SettingsStore settings) {
        WeatherSnapshot weather = WeatherSnapshot.mock(WeatherKind.CLEAR, true, "Asia/Tokyo", 0);
        for (int percent = 30; percent <= 70; percent += 5) {
            settings.setClockPercent(PanelRatio.WIDGET, percent);
            View root = ClockWidgets.render(context, ClockWidgets.Combined.class, settings,
                    Region.DEFAULT, weather, 310, 135).apply(context, new FrameLayout(context));
            for (int width : new int[]{621, 982}) {
                root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(340, View.MeasureSpec.EXACTLY));
                root.layout(0, 0, width, 340);
                View clock = root.findViewById(R.id.widget_clock_slot);
                View image = root.findViewById(R.id.widget_weather_image);
                if (Math.abs(clock.getWidth() - width * percent / 100f) > 1
                        || clock.getWidth() + image.getWidth() != width) {
                    throw new AssertionError("Combined widget split at " + percent + "%, width " + width);
                }
            }
        }
        settings.setClockPercent(PanelRatio.WIDGET, PanelRatio.DEFAULT);
    }

    private static void checkSeconds(Context context, SettingsStore settings, boolean combined, boolean capture)
            throws Exception {
        boolean black = settings.widgetClockBlack(), hours24 = settings.use24Hour();
        Class<?> type = combined ? ClockWidgets.Combined.class : ClockWidgets.Clock.class;
        int width = hours24 ? (combined ? 740 : 415) : (combined ? 290 : 150);
        int height = hours24 ? 210 : (combined ? 135 : 78);
        String name = type.getSimpleName() + (black ? "-black" : "-normal") + (hours24 ? "-24" : "-12");
        long now = hours24 ? 1798208220000L : 1798215420000L; // 23:17:00 / 1:17:00 in Tokyo
        WeatherSnapshot weather = WeatherSnapshot.mock(WeatherKind.CLEAR, true, "Asia/Tokyo", now);
        ViewGroup root = (ViewGroup) ClockWidgets.render(context, type, settings, Region.DEFAULT, weather,
                width, height).apply(context, new FrameLayout(context));
        View time = root.findViewById(black ? R.id.widget_bitmap_time : R.id.widget_time);
        View seconds = root.findViewById(black ? R.id.widget_bitmap_seconds : R.id.widget_seconds);
        View period = root.findViewById(black ? R.id.widget_bitmap_period
                : settings.showSeconds() ? R.id.widget_period : R.id.widget_period_only);
        float clockWidth = combined ? width * .55f : width;
        if (black) {
            RemoteViews frame = new RemoteViews(context.getPackageName(), R.layout.widget_dashboard);
            LegacyWidgetClock.draw(frame, context, settings, clockWidth, height, now, false);
            frame.reapply(context, root);
        } else {
            ((TextClock) time).setText(hours24 ? "23:17" : "1:17");
            ((TextClock) root.findViewById(R.id.widget_date)).setText(
                    hours24 ? "2026年12月25日 金曜日" : "2026年12月26日 土曜日");
            if (!hours24) ((TextClock) period).setText("午前");
            if (settings.showSeconds()) {
                TextClock digits = (TextClock) seconds;
                if (!"ss".contentEquals(digits.getFormat24Hour()) || !"ss".contentEquals(digits.getFormat12Hour()))
                    throw new AssertionError(name + " seconds format");
                digits.setText("00");
            }
        }
        Bitmap preview = draw(context, root, width, height);
        try {
            if ((seconds.getHeight() > 0) != settings.showSeconds()) throw new AssertionError(name + " visibility");
            if ((period.getHeight() > 0) == hours24) throw new AssertionError(name + " AM/PM visibility");
            if (!settings.showSeconds()) return;
            if (capture) save(context, preview, "widget-" + name + ".png");
            Rect main = ink(root, time, preview, 0xfff5f4fe);
            Rect small = ink(root, seconds, preview, Color.WHITE);
            float ratio = small.height() / (float) main.height();
            if (main.isEmpty() || small.isEmpty() || Math.abs(ratio - .34f) > .04f
                    || Math.abs(small.bottom - main.bottom) > Math.max(3, main.height() * .025f)
                    || small.left < main.right || small.left - main.right > main.height() * .35f) {
                throw new AssertionError(name + " time=" + main + " seconds=" + small + " ratio=" + ratio);
            }
            if (!hours24 && period.getBottom() > seconds.getTop()) throw new AssertionError(name + " AM/PM above seconds");
            int left = time.getLeft(), secondsWidth = seconds.getWidth();
            if (black) {
                RemoteViews delta = new RemoteViews(context.getPackageName(), R.layout.widget_dashboard);
                LegacyWidgetClock.draw(delta, context, settings, clockWidth, height, now + 11000, true);
                delta.reapply(context, root);
                if (!"11".contentEquals(seconds.getContentDescription())) throw new AssertionError(name + " tick");
            } else {
                ((TextClock) seconds).setText("11");
            }
            layout(root, preview.getWidth(), preview.getHeight());
            if (time.getLeft() != left || seconds.getWidth() != secondsWidth)
                throw new AssertionError(name + " clock moved from 00 to 11 seconds");
        } finally { preview.recycle(); }
    }

    // Measure the visible digits after density scaling, excluding transparent bitmap padding.
    private static Rect ink(ViewGroup root, View view, Bitmap bitmap, int color) {
        Rect area = new Rect(0, 0, view.getWidth(), view.getHeight());
        root.offsetDescendantRectToMyCoords(view, area);
        Rect result = new Rect();
        if (area.intersect(0, 0, bitmap.getWidth(), bitmap.getHeight())) {
            for (int y = area.top; y < area.bottom; y++) {
                for (int x = area.left; x < area.right; x++) {
                    if (bitmap.getPixel(x, y) == color) result.union(x, y, x + 1, y + 1);
                }
            }
        }
        return result;
    }

    private static void savePreview(Context context, Class<?> type, View root, int widthDp, int heightDp) throws Exception {
        TextClock time = root.findViewById(R.id.widget_time);
        if (time != null) {
            time.setText("14:28");
            ((TextClock) root.findViewById(R.id.widget_date)).setText("2026年12月9日 水曜日");
        }
        Bitmap preview = draw(context, root, widthDp, heightDp);
        try {
            save(context, preview, "widget_" + type.getSimpleName().toLowerCase(java.util.Locale.ROOT) + ".png");
        } finally { preview.recycle(); }
    }

    private static Bitmap draw(Context context, View root, int widthDp, int heightDp) {
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(widthDp * density);
        int height = Math.round(heightDp * density);
        layout(root, width, height);
        Bitmap preview = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(preview));
        return preview;
    }

    private static void layout(View root, int width, int height) {
        root.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, width, height);
    }

    private static void save(Context context, Bitmap preview, String name) throws Exception {
        try (FileOutputStream stream = new FileOutputStream(new File(context.getCacheDir(), name))) {
            preview.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
    }
}
