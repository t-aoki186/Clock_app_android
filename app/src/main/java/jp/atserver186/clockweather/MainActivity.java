package jp.atserver186.clockweather;

import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.DisplayCutout;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.Locale;

public final class MainActivity extends Activity {
    private static final long SHIFT_INTERVAL_MS = 60_000L;
    private static final int[][] SHIFT = {{0, 0}, {4, -3}, {-3, 4}, {4, 4}, {-4, -4}};

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable clockTick = this::tick;
    private final Runnable widgetFontsChanged = () -> ClockWidgets.refreshAll(this);
    private final Runnable shiftTick = this::shift;
    private final BroadcastReceiver clockChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            configureClock();
            lastDayMinute = Long.MIN_VALUE;
            tick();
        }
    };

    private SettingsStore settings;
    private ReleaseChecker releases;
    private String pendingRelease;
    private String shownRelease;
    private Dialog releaseDialog;
    private WeatherRepository repository;
    private BackgroundImages images;
    private BackgroundView background;
    private DashboardView dashboard;
    private FrameLayout root;
    private FrameLayout settingsLayer;
    private SettingsScreen settingsScreen;
    private Region region;
    private WeatherSnapshot forecast;
    private boolean loading;
    private boolean failed;
    private boolean started;
    private boolean demo;
    private DemoPicker demoPicker;
    private Long mockTime;
    private boolean dark;
    private boolean showStatus;
    private boolean showNavigation;
    private boolean daylight;
    private long lastDayMinute = Long.MIN_VALUE;
    private int shiftIndex;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new SettingsStore(this);
        releases = new ReleaseChecker(this);
        if (state != null) shownRelease = state.getString("shown_release");
        repository = new WeatherRepository(this);
        images = new BackgroundImages(this);
        region = settings.region();

        root = new FrameLayout(this);
        root.setBackgroundColor(0xff111e36);
        background = new BackgroundView(this, images);
        background.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        root.addView(background, fill());
        dashboard = new DashboardView(this, this::refreshWeather, this::openSettings, this::openDemo);
        root.addView(dashboard, fill());
        root.addView(dashboard.controls, fill());
        settingsLayer = new FrameLayout(this);
        settingsLayer.setVisibility(View.GONE);
        root.addView(settingsLayer, fill());
        root.setOnApplyWindowInsetsListener(this::applyInsets);
        setWindowDefaults();
        setContentView(root);

        repository.setRegion(region);
        if (state == null) applyDemo(getIntent());
        else if (state.containsKey("demo_weather")) {
            if (state.containsKey("demo_time")) mockTime = state.getLong("demo_time");
            setDemo(WeatherKind.valueOf(state.getString("demo_weather")), state.getBoolean("demo_day"));
        }
        repository.setListener(this::onWeather);
        applySettings();
        if (state != null && state.getBoolean("settings_open")) {
            openSettings();
            settingsScreen.restore(state);
            settingsScreen.restorePendingImageSlot(state.getString("image_slot"));
        }
        if (state != null && state.getBoolean("demo_picker")) {
            if (state.containsKey("draft_weather")) {
                openDemo(WeatherKind.valueOf(state.getString("draft_weather")), state.getBoolean("draft_day"));
            } else openDemo();
        }
    }

    @Override protected void onStart() {
        super.onStart();
        started = true;
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(clockChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(clockChanges, filter);
        LegacyWidgetClock.schedule(this);
        repository.start();
        applySettings();
        if (!demo) releases.start(version -> {
            if (version.equals(shownRelease)) return;
            pendingRelease = version;
            showPendingRelease();
        });
    }

    @Override protected void onStop() {
        dashboard.dismissControls();
        started = false;
        releases.stop();
        unregisterReceiver(clockChanges);
        main.removeCallbacks(clockTick);
        main.removeCallbacks(shiftTick);
        dashboard.stopMotion();
        background.setRunning(false);
        repository.stop();
        if (settingsScreen != null) settingsScreen.onStop();
        main.removeCallbacks(widgetFontsChanged);
        ClockWidgets.refreshAll(this);
        if (ClockWidgets.hasWeather(this)) WidgetForecastJob.request(this);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (releaseDialog != null) releaseDialog.dismiss();
        if (demoPicker != null) demoPicker.dialog.dismiss();
        if (settingsScreen != null) settingsScreen.dispose();
        repository.dispose();
        background.release();
        images.close();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        if (settingsScreen != null) settingsScreen.onConfigurationChanged();
        dashboard.requestLayout();
        root.requestApplyInsets();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyDemo(intent);
        applySettings();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        if (releaseDialog == null) state.putString("shown_release", shownRelease);
        state.putBoolean("settings_open", settingsScreen != null);
        if (demoPicker != null) {
            state.putBoolean("demo_picker", true);
            state.putString("draft_weather", demoPicker.selected.name());
            state.putBoolean("draft_day", demoPicker.isDay());
        }
        if (demo && forecast != null) {
            state.putString("demo_weather", forecast.kind.name());
            state.putBoolean("demo_day", daylight);
            if (mockTime != null) state.putLong("demo_time", mockTime);
        }
        if (settingsScreen != null) {
            state.putString("image_slot", settingsScreen.pendingImageSlot());
            settingsScreen.save(state);
        }
        super.onSaveInstanceState(state);
    }

    @Override public void onBackPressed() {
        if (settingsScreen != null) {
            if (!settingsScreen.navigateUp()) closeSettings();
        }
        else if (!dashboard.dismissControls()) super.onBackPressed();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && root != null) {
            applyWindow();
            showPendingRelease();
        }
    }

    private void showPendingRelease() {
        if (pendingRelease == null || !started || isFinishing() || isDestroyed() || !hasWindowFocus()
                || settingsScreen != null || demoPicker != null || demo || releaseDialog != null
                || dashboard.controls.isShown()) return;
        String version = pendingRelease;
        pendingRelease = null;
        shownRelease = version;
        SettingsWidgets ui = new SettingsWidgets(this, dark);
        releaseDialog = ReleaseDialog.create(ui, ReleaseChecker.installedName(this), version,
                () -> releases.ignore(version));
        releaseDialog.setOnDismissListener(dialog -> releaseDialog = null);
        ui.show(releaseDialog);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (settingsScreen != null) settingsScreen.onActivityResult(requestCode, resultCode, data);
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (settingsScreen != null) settingsScreen.onRequestPermissionsResult(code, permissions, results);
    }

    private void openSettings() {
        if (settingsScreen != null) return;
        settingsScreen = new SettingsScreen(this, settings, images, repository, this::closeSettings,
                this::applySettings, () -> {
                    applyDashboardFonts();
                    main.removeCallbacks(widgetFontsChanged);
                    main.postDelayed(widgetFontsChanged, 300);
                });
        settingsLayer.addView(settingsScreen.view(), fill());
        dashboard.setVisibility(View.INVISIBLE);
        settingsLayer.setVisibility(View.VISIBLE);
        enter(settingsLayer);
        applySettings();
    }

    private void openDemo() {
        openDemo(forecast == null ? WeatherKind.UNKNOWN : forecast.kind, daylight);
    }

    private void openDemo(WeatherKind kind, boolean day) {
        if (demoPicker != null) return;
        SettingsWidgets ui = new SettingsWidgets(this, dark);
        demoPicker = new DemoPicker(ui, kind, day, demo, (weather, daytime) -> {
            mockTime = null;
            setDemo(weather, daytime);
        });
        demoPicker.dialog.setOnDismissListener(dialog -> demoPicker = null);
        ui.show(demoPicker.dialog);
    }

    private void setDemo(WeatherKind kind, boolean day) {
        demo = kind != null;
        repository.setMock(kind, demo ? day : null);
    }

    private void closeSettings() {
        if (settingsScreen == null) return;
        settingsScreen.dispose();
        settingsScreen = null;
        settingsLayer.animate().cancel();
        settingsLayer.setVisibility(View.GONE);
        settingsLayer.removeAllViews();
        dashboard.setVisibility(View.VISIBLE);
        enter(dashboard);
        applySettings();
    }

    private void enter(View view) {
        view.animate().cancel();
        if (!settings.motionEnabled()) {
            view.setAlpha(1f);
            view.setTranslationY(0);
            return;
        }
        view.setAlpha(0f);
        view.setTranslationY(DashboardStyle.dp(this, 8));
        view.animate().alpha(1f).translationY(0).setDuration(245)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }

    private void applySettings() {
        dashboard.setHapticFeedbackEnabled(settings.hapticsEnabled());
        Region selected = settings.region();
        region = selected;
        repository.setRegion(selected);
        repository.setIntervalMinutes(settings.refreshMinutes());
        dark = settings.darkMode(this);
        if (settingsScreen != null) settingsLayer.setBackgroundColor(settingsScreen.surfaceColor());
        dashboard.showColors(!dark && !demo && !settings.backgroundEnabled());
        applyWindow();
        configureClock();
        lastDayMinute = Long.MIN_VALUE;
        tick();
        updateWeatherPanel();
        boolean dashboardActive = started && settingsScreen == null;
        background.setRunning(dashboardActive && settings.motionEnabled());
        main.removeCallbacks(shiftTick);
        if (dashboardActive && settings.burnIn()) main.postDelayed(shiftTick, SHIFT_INTERVAL_MS);
        else if (shiftIndex != 0 && !settings.burnIn()) {
            shiftIndex = 0;
            dashboard.shift(0, 0);
        }
    }

    private void configureClock() {
        applyDashboardFonts();
        dashboard.clock.configure(settings.clockZone(), settings.use24Hour(), settings.showSeconds(), settings.showDate());
    }

    private void applyDashboardFonts() {
        dashboard.clock.applyFonts(settings);
        dashboard.weather.applyFonts(settings, false);
    }

    private void tick() {
        if (pendingRelease != null) showPendingRelease();
        main.removeCallbacks(clockTick);
        long now = mockTime != null ? mockTime : System.currentTimeMillis();
        dashboard.clock.tick(now);
        if (lastDayMinute != now / 60000L) {
            lastDayMinute = now / 60000L;
            if (forecast == null) {
                String zone = region.zoneId;
                if (zone == null) {
                    int minutes = (int) Math.round(region.longitude * 4);
                    zone = String.format(Locale.ROOT, "GMT%c%02d:%02d", minutes < 0 ? '-' : '+',
                            Math.abs(minutes) / 60, Math.abs(minutes) % 60);
                }
                daylight = WeatherSnapshot.isLocalDay(zone, now);
            } else {
                daylight = forecast.isDay(now);
            }
            background.render(forecast == null ? WeatherKind.UNKNOWN : forecast.kind, daylight,
                    demo || settings.backgroundEnabled(), demo || settings.autoBackground(), settings.motionEnabled() && settings.animationsEnabled(),
                    settings.brightness(), dark);
            dashboard.weather.setDaylight(daylight);
        }
        if (started && settingsScreen == null && mockTime == null) {
            main.postDelayed(clockTick, ClockFormats.nextTickDelay(now, settings.showSeconds()));
        }
    }

    private void onWeather(WeatherSnapshot snapshot, boolean isLoading, boolean hasFailed) {
        dashboard.showColors(!dark && !demo && !settings.backgroundEnabled());
        forecast = snapshot;
        loading = isLoading;
        failed = hasFailed;
        lastDayMinute = Long.MIN_VALUE;
        tick();
        updateWeatherPanel();
    }

    private void updateWeatherPanel() {
        dashboard.showRefreshing(loading, demo);
        dashboard.weather.update(region, forecast, loading, failed, settings.fahrenheit(), daylight, demo);
    }

    private void refreshWeather() {
        if (repository.refresh()) Toast.makeText(this, R.string.dashboard_refresh_queued, Toast.LENGTH_SHORT).show();
    }

    private void shift() {
        if (!started || settingsScreen != null || !settings.burnIn()) return;
        shiftIndex = (shiftIndex + 1) % SHIFT.length;
        dashboard.shift(SHIFT[shiftIndex][0], SHIFT[shiftIndex][1]);
        main.postAtTime(shiftTick, SystemClock.uptimeMillis() + SHIFT_INTERVAL_MS);
    }

    private void applyDemo(Intent intent) {
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0 || intent == null) return;
        String name = intent.getStringExtra("mock_weather");
        WeatherKind kind = null;
        if (name != null) {
            try { kind = WeatherKind.valueOf(name.toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException ignored) { }
        }
        mockTime = kind != null && intent.hasExtra("mock_time") ? intent.getLongExtra("mock_time", 0) : null;
        setDemo(kind, intent.getBooleanExtra("mock_day", true));
    }

    private void setWindowDefaults() {
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) window.setDecorFitsSystemWindows(false);
        if (Build.VERSION.SDK_INT < 35) {
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
        }
        if (Build.VERSION.SDK_INT >= 29) window.setNavigationBarContrastEnforced(false);
    }

    private void applyWindow() {
        Window window = getWindow();
        if (settings.keepAwake()) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        showStatus = !settings.fullScreen() && !settings.hideStatus();
        showNavigation = !settings.fullScreen() && !settings.hideNavigation();
        boolean light = !dark && (settingsScreen != null || !settings.backgroundEnabled());
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController bars = window.getInsetsController();
            if (bars != null) {
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                if (showStatus) bars.show(WindowInsets.Type.statusBars());
                else bars.hide(WindowInsets.Type.statusBars());
                if (showNavigation) bars.show(WindowInsets.Type.navigationBars());
                else bars.hide(WindowInsets.Type.navigationBars());
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                bars.setSystemBarsAppearance(light ? mask : 0, mask);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
            if (!showStatus) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN;
            if (!showNavigation) flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION;
            if (light && Build.VERSION.SDK_INT >= 23) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (light && Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            window.getDecorView().setSystemUiVisibility(flags);
            window.setStatusBarColor(light && Build.VERSION.SDK_INT < 23 ? 0xff526288 : Color.TRANSPARENT);
            window.setNavigationBarColor(light && Build.VERSION.SDK_INT < 26 ? 0xff526288 : Color.TRANSPARENT);
        }
        root.requestApplyInsets();
    }

    private WindowInsets applyInsets(View view, WindowInsets insets) {
        int left;
        int top;
        int right;
        int bottom;
        int settingsBottom;
        if (Build.VERSION.SDK_INT >= 30) {
            Insets safe = insets.getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
            int types = 0;
            if (showStatus) types |= WindowInsets.Type.statusBars();
            if (showNavigation) types |= WindowInsets.Type.navigationBars();
            Insets bars = insets.getInsetsIgnoringVisibility(types);
            left = Math.max(safe.left, bars.left);
            top = Math.max(safe.top, bars.top);
            right = Math.max(safe.right, bars.right);
            bottom = Math.max(safe.bottom, bars.bottom);
            settingsBottom = Math.max(bottom, insets.getInsets(WindowInsets.Type.ime()).bottom);
        } else {
            left = showNavigation ? Math.max(insets.getStableInsetLeft(), insets.getSystemWindowInsetLeft()) : 0;
            top = showStatus ? Math.max(insets.getStableInsetTop(), insets.getSystemWindowInsetTop()) : 0;
            right = showNavigation ? Math.max(insets.getStableInsetRight(), insets.getSystemWindowInsetRight()) : 0;
            bottom = showNavigation ? insets.getStableInsetBottom() : 0;
            int actualBottom = insets.getSystemWindowInsetBottom();
            if (showNavigation && settingsScreen == null) bottom = Math.max(bottom, actualBottom);
            // Some Lollipop builds report zero insets with the legacy edge-to-edge flags.
            if (showStatus && top == 0 && Build.VERSION.SDK_INT <= 22) top = DashboardStyle.dp(this, 24);
            if (Build.VERSION.SDK_INT >= 28) {
                DisplayCutout cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    left = Math.max(left, cutout.getSafeInsetLeft());
                    top = Math.max(top, cutout.getSafeInsetTop());
                    right = Math.max(right, cutout.getSafeInsetRight());
                    bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                }
            }
            settingsBottom = actualBottom > insets.getStableInsetBottom() ? actualBottom : bottom;
        }
        dashboard.setPadding(left, top, right, bottom);
        settingsLayer.setPadding(left, top, right, settingsBottom);
        return insets;
    }

    private static FrameLayout.LayoutParams fill() {
        return new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }
}
