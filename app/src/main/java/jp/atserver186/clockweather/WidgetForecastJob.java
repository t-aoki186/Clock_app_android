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

    private static final int NEXT_ID = ID + 1;
    private static int runningId;

    private static long nextFetch(Context context, SettingsStore settings, Region region, long now) {
        SharedPreferences limits = context.getSharedPreferences("widget_weather", MODE_PRIVATE);
        long next = limits.getLong("retry_after", 0);
        long last = limits.getLong("last_request", 0);
        if (last <= now && region.cacheKey().equals(limits.getString("last_region", ""))) {
            next = Math.max(next, last + 5 * 60_000L);
        }
        WeatherSnapshot cached = new WeatherCache(context).get(region);
        if (cached != null && cached.fetchedAt <= now) {
            next = Math.max(next, cached.fetchedAt + settings.refreshMinutes() * 60_000L);
        }
        return Math.max(now, next);
    }

    static void request(Context context) {
        if (runningId == 0) schedule(context, 0);
    }

    private static void schedule(Context context, int finishingId) {
        if (!ClockWidgets.hasWeather(context)) return;
        SettingsStore settings = new SettingsStore(context);
        Region region = settings.region();
        long now = System.currentTimeMillis();
        long due = nextFetch(context, settings, region, now);
        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        int id = finishingId == ID ? NEXT_ID : ID;
        for (JobInfo job : scheduler.getAllPendingJobs()) {
            int pending = job.getId();
            if ((pending != ID && pending != NEXT_ID) || pending == finishingId) continue;
            id = pending;
            long previous = job.getExtras().getLong("due", -1);
            if (region.cacheKey().equals(job.getExtras().getString("region"))
                    && (previous == due || (previous <= now && due == now))) return;
        }
        android.os.PersistableBundle extras = new android.os.PersistableBundle();
        extras.putLong("due", due);
        extras.putString("region", region.cacheKey());
        scheduler.schedule(new JobInfo.Builder(id, new ComponentName(context, WidgetForecastJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true)
                .setMinimumLatency(due - now).setExtras(extras).build());
    }

    static void cancel(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getSystemService(JOB_SCHEDULER_SERVICE);
        scheduler.cancel(ID);
        scheduler.cancel(NEXT_ID);
    }

    @Override public boolean onStartJob(JobParameters params) {
        if (runningId != 0 || !ClockWidgets.hasWeather(this)) return false;
        SettingsStore settings = new SettingsStore(this);
        Region region = settings.region();
        long now = System.currentTimeMillis();
        if (nextFetch(this, settings, region, now) > now) {
            schedule(this, params.getJobId());
            return false;
        }
        runningId = params.getJobId();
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
                schedule(WidgetForecastJob.this, params.getJobId());
                runningId = 0;
                jobFinished(params, false);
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
        if (runningId != params.getJobId()) return false;
        runningId = 0;
        generation++;
        if (task != null) task.cancel(true);
        task = null;
        return true;
    }

    @Override public void onDestroy() {
        runningId = 0;
        generation++;
        worker.shutdownNow();
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
