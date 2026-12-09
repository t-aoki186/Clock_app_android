package jp.atserver186.clockweather;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** All weather widgets share one network-constrained fetch and the dashboard's live cache. */
public final class WidgetForecastJob extends JobService {
    private static final int ID = 3801;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Future<?> task;
    private int generation;

    private static boolean due(Context context, SettingsStore settings, Region region) {
        long now = System.currentTimeMillis();
        SharedPreferences limits = context.getSharedPreferences("widget_weather", MODE_PRIVATE);
        if (limits.getLong("retry_after", 0) > now) return false;
        long elapsed = now - limits.getLong("last_request", 0);
        if (elapsed >= 0 && elapsed < 60_000L && region.cacheKey().equals(limits.getString("last_region", ""))) return false;
        WeatherSnapshot cached = new WeatherCache(context).get(region);
        return cached == null || cached.fetchedAt > now || now - cached.fetchedAt >= settings.refreshMinutes() * 60_000L;
    }

    static void request(Context context) {
        SettingsStore settings = new SettingsStore(context);
        if (!due(context, settings, settings.region())) return;
        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        for (JobInfo job : scheduler.getAllPendingJobs()) if (job.getId() == ID) return;
        scheduler.schedule(new JobInfo.Builder(ID, new ComponentName(context, WidgetForecastJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }

    static void cancel(Context context) {
        ((JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE)).cancel(ID);
    }

    @Override public boolean onStartJob(JobParameters params) {
        SettingsStore settings = new SettingsStore(this);
        Region region = settings.region();
        if (!ClockWidgets.hasWeather(this) || !due(this, settings, region)) return false;
        long started = System.currentTimeMillis();
        SharedPreferences limits = getSharedPreferences("widget_weather", MODE_PRIVATE);
        limits.edit().putLong("last_request", started).putString("last_region", region.cacheKey()).apply();
        int current = ++generation;
        task = worker.submit(() -> {
            String response = fetch(region, started, limits);
            main.post(() -> {
                if (current != generation) return;
                WeatherCache cache = new WeatherCache(WidgetForecastJob.this);
                WeatherSnapshot latest = cache.get(region);
                if (response != null && (latest == null || latest.fetchedAt <= started)) {
                    cache.save(region, response, System.currentTimeMillis());
                }
                task = null;
                ClockWidgets.refreshAll(WidgetForecastJob.this);
                jobFinished(params, false);
                if (!settings.region().cacheKey().equals(region.cacheKey()) && ClockWidgets.hasWeather(WidgetForecastJob.this)) {
                    request(WidgetForecastJob.this);
                }
            });
        });
        return true;
    }

    private String fetch(Region region, long started, SharedPreferences limits) {
        try {
            String response = new WeatherClient(new WeatherHttp(this)).fetch(region);
            WeatherClient.parse(response, region, started);
            return response;
        } catch (WeatherHttp.RateLimitException limit) {
            limits.edit().putLong("retry_after", System.currentTimeMillis() + limit.retryAfterMillis).apply();
        } catch (IOException | JSONException unavailable) {
            // Retain the last successful forecast.
        }
        return null;
    }

    @Override public boolean onStopJob(JobParameters params) {
        generation++;
        if (task != null) task.cancel(true);
        task = null;
        return true;
    }

    @Override public void onDestroy() {
        generation++;
        worker.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
