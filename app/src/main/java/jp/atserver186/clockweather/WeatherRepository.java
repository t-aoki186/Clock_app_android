package jp.atserver186.clockweather;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;

import org.json.JSONException;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Owns forecast state and timers. Call its lifecycle and UI methods on the main thread. */
public final class WeatherRepository {
    private static final long MINUTE = 60_000L;
    private static final long DIFFERENT_REGION_COOLDOWN = 5_000;
    private static final long SEARCH_COOLDOWN = 1_000;
    private static final long SEARCH_CACHE_AGE = 10 * MINUTE;

    public interface Listener {
        void onWeather(WeatherSnapshot data, boolean loading, boolean failed);
    }

    public interface SearchListener {
        void onResults(List<Region> results, boolean failed);
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService forecastWorker = Executors.newSingleThreadExecutor();
    private final ExecutorService searchWorker = Executors.newSingleThreadExecutor();
    private final WeatherClient client;
    private final WeatherGeocoding geocoding;
    private final WeatherCache cache;
    private final Context appContext;
    private final LruCache<String, Long> lastAttempts = new LruCache<>(16);
    private final LruCache<String, SearchResult> lastSearches = new LruCache<>(16);
    private final Runnable forecastTick = this::scheduleForecast;
    private final Runnable searchTick = this::scheduleSearch;

    private Region region = Region.DEFAULT;
    private WeatherSnapshot live;
    private WeatherSnapshot mock;
    private Listener listener;
    private boolean started;
    private boolean disposed;
    private boolean failed;
    private boolean refreshRequested;
    private long interval = 30 * MINUTE;
    private long nextForecast;
    private long forecastRateLimitedUntil;
    private String inFlightRegion;
    private SearchRequest pendingSearch;
    private int searchGeneration;
    private long nextSearch;
    private long searchRateLimitedUntil;
    private boolean searchRunning;

    public WeatherRepository(Context context) {
        WeatherHttp http = new WeatherHttp(context);
        client = new WeatherClient(http);
        geocoding = new WeatherGeocoding(http);
        appContext = context.getApplicationContext();
        cache = new WeatherCache(appContext);
        live = cache.get(region);
    }

    public void setListener(Listener listener) {
        this.listener = listener;
        publish();
    }

    public void setRegion(Region selected) {
        if (region.cacheKey().equals(selected.cacheKey())) {
            region = selected;
            return;
        }
        region = selected;
        live = cache.get(selected);
        refreshRequested = false;
        failed = false;
        publish();
        scheduleForecast();
    }

    public void setIntervalMinutes(int minutes) {
        interval = Math.max(5, Math.min(1440, minutes)) * MINUTE;
        scheduleForecast();
    }

    public void start() {
        if (started || disposed) return;
        started = true;
        publish();
        scheduleForecast();
        scheduleSearch();
    }

    public void stop() {
        started = false;
        main.removeCallbacks(forecastTick);
        main.removeCallbacks(searchTick);
    }

    public void dispose() {
        stop();
        disposed = true;
        listener = null;
        pendingSearch = null;
        main.removeCallbacksAndMessages(null);
        forecastWorker.shutdownNow();
        searchWorker.shutdownNow();
    }

    /** Returns whether the request is waiting for the rate limiter or an older request. */
    public boolean refresh() {
        if (mock != null || region.cacheKey().equals(inFlightRegion)) return false;
        refreshRequested = true;
        scheduleForecast();
        return refreshRequested;
    }

    public void setMock(WeatherKind kind, Boolean day) {
        mock = kind == null ? null
                : WeatherSnapshot.mock(kind, day, region.zoneId, System.currentTimeMillis());
        publish();
        scheduleForecast();
    }

    WeatherSnapshot current() {
        return mock != null ? mock : live;
    }

    private void publish() {
        if (listener == null || disposed) return;
        if (mock != null) {
            listener.onWeather(mock, false, false);
        } else {
            listener.onWeather(live, region.cacheKey().equals(inFlightRegion), failed);
        }
    }

    private void scheduleForecast() {
        main.removeCallbacks(forecastTick);
        if (!started || disposed || mock != null || inFlightRegion != null) return;
        String key = region.cacheKey();
        long now = SystemClock.elapsedRealtime();
        long dueAt = Math.max(nextForecast, forecastRateLimitedUntil);
        long spacing = refreshRequested ? MINUTE : interval;
        Long lastAttempt = lastAttempts.get(key);
        if (lastAttempt != null) dueAt = Math.max(dueAt, lastAttempt + spacing);
        if (live != null) {
            long age = System.currentTimeMillis() - live.fetchedAt;
            if (age >= 0) dueAt = Math.max(dueAt, now + spacing - age);
        }
        if (dueAt > now) {
            main.postDelayed(forecastTick, dueAt - now);
            return;
        }
        Region requested = region;
        refreshRequested = false;
        inFlightRegion = key;
        nextForecast = now + DIFFERENT_REGION_COOLDOWN;
        lastAttempts.put(key, now);
        publish();
        forecastWorker.execute(() -> loadForecast(requested, key));
    }

    private void loadForecast(Region requested, String key) {
        try {
            String response = client.fetch(requested);
            long fetchedAt = System.currentTimeMillis();
            WeatherSnapshot snapshot = WeatherClient.parse(response, requested, fetchedAt);
            main.post(() -> {
                if (disposed) return;
                cache.save(requested, response, fetchedAt);
                if (ClockWidgets.hasWeather(appContext)) ClockWidgets.refreshAll(appContext);
                finishForecast(key, snapshot, 0);
            });
        } catch (IOException | JSONException error) {
            long backoff = error instanceof WeatherHttp.RateLimitException
                    ? ((WeatherHttp.RateLimitException) error).retryAfterMillis : 0;
            main.post(() -> finishForecast(key, null, backoff));
        }
    }

    private void finishForecast(String key, WeatherSnapshot snapshot, long backoff) {
        if (disposed) return;
        inFlightRegion = null;
        if (backoff > 0) forecastRateLimitedUntil = SystemClock.elapsedRealtime() + backoff;
        if (key.equals(region.cacheKey())) {
            failed = snapshot == null;
            if (snapshot != null) live = snapshot;
            if (started) publish();
        }
        scheduleForecast();
    }

    public void search(String query, String language, SearchListener listener) {
        if (disposed) return;
        int generation = ++searchGeneration;
        String input = query.trim();
        String key = language + ":" + input.toLowerCase(Locale.ROOT);
        SearchResult cached = lastSearches.get(key);
        pendingSearch = null;
        if (input.codePointCount(0, input.length()) < 2 || input.length() > 100) {
            main.post(() -> publishSearch(generation, listener, Collections.emptyList(), false));
        } else if (cached != null && SystemClock.elapsedRealtime() - cached.cachedAt < SEARCH_CACHE_AGE) {
            main.post(() -> publishSearch(generation, listener, cached.regions, false));
        } else if (SystemClock.elapsedRealtime() < searchRateLimitedUntil) {
            main.post(() -> publishSearch(generation, listener, Collections.emptyList(), true));
        } else {
            pendingSearch = new SearchRequest(input, language, key, generation, listener);
            scheduleSearch();
        }
    }

    private void scheduleSearch() {
        main.removeCallbacks(searchTick);
        if (!started || disposed || searchRunning || pendingSearch == null) return;
        SearchRequest request = pendingSearch;
        long now = SystemClock.elapsedRealtime();
        SearchResult cached = lastSearches.get(request.key);
        if (cached != null && now - cached.cachedAt < SEARCH_CACHE_AGE) {
            pendingSearch = null;
            publishSearch(request.generation, request.listener, cached.regions, false);
            return;
        }
        if (now < searchRateLimitedUntil) {
            pendingSearch = null;
            publishSearch(request.generation, request.listener, Collections.emptyList(), true);
            return;
        }
        if (nextSearch > now) {
            main.postDelayed(searchTick, nextSearch - now);
            return;
        }
        pendingSearch = null;
        searchRunning = true;
        nextSearch = now + SEARCH_COOLDOWN;
        searchWorker.execute(() -> findRegions(request));
    }

    private void findRegions(SearchRequest request) {
        try {
            List<Region> places = geocoding.search(request.query, request.language);
            main.post(() -> finishSearch(request, places, 0));
        } catch (IOException | JSONException error) {
            long backoff = error instanceof WeatherHttp.RateLimitException
                    ? ((WeatherHttp.RateLimitException) error).retryAfterMillis : 0;
            main.post(() -> finishSearch(request, null, backoff));
        }
    }

    private void finishSearch(SearchRequest request, List<Region> results, long backoff) {
        if (disposed) return;
        searchRunning = false;
        if (backoff > 0) searchRateLimitedUntil = SystemClock.elapsedRealtime() + backoff;
        if (results != null) {
            lastSearches.put(request.key, new SearchResult(results, SystemClock.elapsedRealtime()));
        }
        publishSearch(request.generation, request.listener,
                results != null ? results : Collections.emptyList(), results == null);
        scheduleSearch();
    }

    private void publishSearch(int generation, SearchListener listener, List<Region> results, boolean failed) {
        if (!disposed && generation == searchGeneration) listener.onResults(results, failed);
    }

    private static final class SearchRequest {
        final String query;
        final String language;
        final String key;
        final int generation;
        final SearchListener listener;

        SearchRequest(String query, String language, String key, int generation, SearchListener listener) {
            this.query = query;
            this.language = language;
            this.key = key;
            this.generation = generation;
            this.listener = listener;
        }
    }

    private static final class SearchResult {
        final List<Region> regions;
        final long cachedAt;

        SearchResult(List<Region> regions, long cachedAt) {
            this.regions = regions;
            this.cachedAt = cachedAt;
        }
    }
}
