package jp.atserver186.clockweather;

import android.app.AlarmManager;
import android.app.Application;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Locale;

/** Render bundled clock glyphs in the provider process, including for restricted launcher contexts. */
public final class LegacyWidgetClock extends BroadcastReceiver {
    private static final String TICK = "jp.atserver186.clockweather.WIDGET_MINUTE";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Application active;
    private static long lastMinute = Long.MIN_VALUE;
    private static final BroadcastReceiver DISPLAY = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) MAIN.removeCallbacks(SECOND);
            else refresh(context);
        }
    };
    private static final Runnable SECOND = new Runnable() {
        @Override public void run() {
            if (active == null || !interactive(active)) return;
            SettingsStore settings = new SettingsStore(active);
            if (!enabled(settings) || !settings.showSeconds()) return;
            long now = System.currentTimeMillis();
            update(active, settings, lastMinute == now / 60_000L);
            MAIN.postDelayed(this, ClockFormats.nextTickDelay(System.currentTimeMillis(), true));
        }
    };

    static boolean enabled(SettingsStore settings) {
        return settings.widgetClockBlack();
    }

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) || Intent.ACTION_BOOT_COMPLETED.equals(action)
                || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
            ClockWidgets.refreshAll(context);
            WidgetForecastJob.request(context);
            return;
        }
        if (TICK.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            refresh(context);
        }
    }

    private static void refresh(Context context) {
        SettingsStore settings = new SettingsStore(context);
        if (enabled(settings) && interactive(context)) update(context, settings, false);
        schedule(context);
    }

    private static boolean interactive(Context context) {
        return ((PowerManager) context.getSystemService(Context.POWER_SERVICE)).isInteractive();
    }

    static void schedule(Context context) {

        Application app = (Application) context.getApplicationContext();
        SettingsStore settings = new SettingsStore(app);
        AppWidgetManager manager = AppWidgetManager.getInstance(app);
        boolean needed = enabled(settings) && (ids(app, manager, ClockWidgets.Clock.class).length > 0
                || ids(app, manager, ClockWidgets.Combined.class).length > 0);
        AlarmManager alarm = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        Intent tick = new Intent(app, LegacyWidgetClock.class).setAction(TICK);
        int flags = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;
        PendingIntent next = PendingIntent.getBroadcast(app, 0, tick, needed ? flags : flags | PendingIntent.FLAG_NO_CREATE);
        MAIN.removeCallbacks(SECOND);
        if (!needed) {
            if (next != null) { alarm.cancel(next); next.cancel(); }
            if (active != null) { active.unregisterReceiver(DISPLAY); active = null; }
            return;
        }
        if (active == null) {
            active = app;
            IntentFilter filter = new IntentFilter(Intent.ACTION_SCREEN_ON);
            filter.addAction(Intent.ACTION_SCREEN_OFF);
            if (Build.VERSION.SDK_INT >= 31) filter.addAction(Intent.ACTION_TIME_TICK);
            app.registerReceiver(DISPLAY, filter);
        }
        long now = System.currentTimeMillis();
        // Non-wakeup; restores the display after process eviction without keeping a service alive.
        long nextMinute = now + ClockFormats.nextTickDelay(now, false);
        if (Build.VERSION.SDK_INT >= 31 && !alarm.canScheduleExactAlarms()) {
            // TIME_TICK drives visible minutes. This non-wakeup backup can restart an evicted process.
            alarm.set(AlarmManager.RTC, nextMinute, next);
        } else {
            try {
                scheduleExactMinute(alarm, nextMinute, next);
            } catch (SecurityException revoked) {
                alarm.set(AlarmManager.RTC, nextMinute, next);
            }
        }
        if (interactive(app) && settings.showSeconds()) MAIN.postDelayed(SECOND, ClockFormats.nextTickDelay(now, true));
    }

    // The caller checks exact-alarm access on API 31+.
    @android.annotation.SuppressLint("MissingPermission")
    private static void scheduleExactMinute(AlarmManager alarm, long nextMinute, PendingIntent next) {
        alarm.setExact(AlarmManager.RTC, nextMinute, next);
    }

    private static int[] ids(Context context, AppWidgetManager manager, Class<?> provider) {
        return manager.getAppWidgetIds(new ComponentName(context, provider));
    }

    private static void update(Context context, SettingsStore settings, boolean secondsOnly) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        long now = System.currentTimeMillis();
        if (!secondsOnly) lastMinute = now / 60_000L;
        for (Class<?> provider : new Class<?>[]{ClockWidgets.Clock.class, ClockWidgets.Combined.class}) {
            int[] widgets = ids(context, manager, provider);
            if (widgets.length == 0) continue;
            if (!secondsOnly) {
                // Replace the entire cached view at minute boundaries and after a cold start.
                ClockWidgets.update(context, manager, provider, widgets);
                continue;
            }
            boolean combined = provider == ClockWidgets.Combined.class;
            int percent = combined ? settings.clockPercent(PanelRatio.WIDGET) : PanelRatio.DEFAULT;
            for (int id : widgets) {
                Bundle size = manager.getAppWidgetOptions(id);
                int width = size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
                int height = size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
                if (width <= 0) width = combined ? 290 : 150;
                if (height <= 0) height = combined ? 115 : 78;
                RemoteViews delta = new RemoteViews(context.getPackageName(), ClockWidgets.dashboardLayout(percent));
                draw(delta, context, settings, combined ? width * percent / 100f : width, height, now, secondsOnly);
                manager.partiallyUpdateAppWidget(id, delta);
            }
        }
    }

    static void draw(RemoteViews views, Context context, SettingsStore settings, float width, int height,
                     long now, boolean secondsOnly) {
        float size = ClockWidgets.clockSize(settings, width, height);
        WidgetText.Glyphs seconds = null;
        if (settings.showSeconds()) {
            String value = String.format(Locale.ROOT, "%02d", (now / 1000L) % 60);
            seconds = WidgetText.set(views, R.id.widget_bitmap_seconds, context, value,
                    size * DashboardStyle.SECONDS_RATIO, width * .18f, DashboardStyle.SECONDS_COLOR,
                    settings, WidgetText.Role.CLOCK);
        }
        if (secondsOnly) return;
        ClockFormats formats = new ClockFormats(Locale.forLanguageTag(context.getString(R.string.clock_locale_tag)),
                context.getString(R.string.clock_date_pattern), settings.clockZone(), settings.use24Hour());
        float timeWidth = width * (seconds != null ? .82f : settings.use24Hour() ? .98f : .75f);
        WidgetText.Glyphs time = WidgetText.set(views, R.id.widget_bitmap_time, context, formats.time(now),
                size, timeWidth, 0xfff5f4fe, settings, WidgetText.Role.CLOCK);
        if (settings.showDate()) WidgetText.set(views, R.id.widget_bitmap_date, context, formats.date(now),
                Math.min(24, Math.min(width / 15, height * .19f)), width, 0xffdce4f9, settings, WidgetText.Role.CLOCK);
        WidgetText.Glyphs period = settings.use24Hour() ? null : WidgetText.set(views, R.id.widget_bitmap_period,
                context, formats.period(now), Math.min(14, size * .23f), width * .22f, 0xffdce4f9,
                settings, WidgetText.Role.CLOCK);
        // ImageView has no text baseline. Compensate for the transparent area below the digits.
        int dpi = context.getResources().getDisplayMetrics().densityDpi;
        int gap = 0, bottom = 0;
        if (seconds != null) {
            gap = context.getResources().getDimensionPixelSize(R.dimen.clock_seconds_gap);
            bottom = time.belowBaseline(dpi) - seconds.belowBaseline(dpi);
        } else if (period != null) {
            bottom = (time.bitmap.getScaledHeight(dpi) - period.bitmap.getScaledHeight(dpi)) / 2;
        }
        views.setViewPadding(R.id.widget_bitmap_suffix, gap, 0, 0, Math.max(0, bottom));
        views.setViewVisibility(R.id.widget_bitmap_seconds, settings.showSeconds() ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_bitmap_date, settings.showDate() ? View.VISIBLE : View.GONE);
        views.setViewVisibility(R.id.widget_bitmap_period, settings.use24Hour() ? View.GONE : View.VISIBLE);
    }
}
