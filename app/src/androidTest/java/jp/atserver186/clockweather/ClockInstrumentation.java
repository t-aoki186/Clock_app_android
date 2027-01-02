package jp.atserver186.clockweather;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;

public final class ClockInstrumentation extends Instrumentation {
    private boolean liveWeather;
    private boolean liveReleases;
    private boolean captureUi;
    private String glyphSample;
    private boolean widgetHost;

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        liveWeather = arguments != null && "true".equals(arguments.getString("live_weather"));
        liveReleases = arguments != null && "true".equals(arguments.getString("live_releases"));
        captureUi = arguments != null && "true".equals(arguments.getString("capture_ui"));
        widgetHost = arguments != null && "true".equals(arguments.getString("widget_host"));
        glyphSample = arguments == null ? null : arguments.getString("glyph_sample");
        start();
    }

    @Override public void onStart() {
        Bundle report = new Bundle();
        try {
            Context context = getTargetContext();
            if (glyphSample != null) {
                runOnMainSync(() -> WidgetGlyphSamples.write(context, glyphSample));
                finish(Activity.RESULT_OK, report);
                return;
            }
            WeatherChecks.run(context);
            WeatherTlsChecks.run();
            BackgroundChecks.run(this, context);
            SettingsChecks.run(context);
            ReleaseChecks.run(context);
            verifyDashboard(context);
            verifyScreenSaver(context);
            WidgetChecks.run(this, context, captureUi);
            if (widgetHost) WidgetChecks.bind(this, context);
            if (liveWeather) verifyLiveWeather(context);
            ReleaseVersion latest = liveReleases ? GitHubReleases.latest() : null;
            if (liveReleases) require(latest != null, "live GitHub release");
            report.putString("stream", "\nPASS: weather, backgrounds, settings, font rendering, landscape navigation, all demo scenes, four home widgets\n"
                    + "PASS: panel ratios, settings previews, widget widths and vertical split\n"
                    + "PASS: screen saver settings, live samples, both orientations and styles, full screen\n"
                    + "PASS: release comparison, retry, suppression, both dialog themes and actions\n"
                    + (liveReleases ? "PASS: live GitHub release v" + latest + "\n" : "")
                    + (widgetHost ? "PASS: four system-bound widget host views\n" : "")
                    + (liveWeather ? "PASS: live Open-Meteo forecast and geocoding HTTPS\n" : ""));
            finish(Activity.RESULT_OK, report);
        } catch (Throwable failure) {
            StringWriter trace = new StringWriter();
            failure.printStackTrace(new PrintWriter(trace));
            report.putString("stream", "\nFAIL\n" + trace);
            finish(Activity.RESULT_CANCELED, report);
        }
    }

    private static void verifyLiveWeather(Context context) throws Exception {
        WeatherHttp transport = new WeatherHttp(context);
        String json = new WeatherClient(transport).fetch(Region.DEFAULT);
        WeatherSnapshot forecast = WeatherClient.parse(json, Region.DEFAULT, System.currentTimeMillis());
        require(!Double.isNaN(forecast.temperatureC), "live forecast must contain a current temperature");
        require(!new WeatherGeocoding(transport).search("東京", "ja").isEmpty(),
                "live geocoding must return a region for 東京");
    }

    private void verifyDashboard(Context context) throws Throwable {
        long time = 1_767_533_645_000L;
        Intent intent = new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra("mock_weather", "SNOW").putExtra("mock_day", false).putExtra("mock_time", time);
        Activity activity = startActivitySync(intent);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try {
                View decor = activity.getWindow().getDecorView();
                SettingsStore settings = new SettingsStore(context);
                ClockFormats clock = new ClockFormats(Locale.JAPAN, activity.getString(R.string.clock_date_pattern),
                        settings.clockZone(), settings.use24Hour());
                require(textVisible(decor, clock.time(time)), "mock time should be displayed");
                require(textVisible(decor, activity.getString(WeatherKind.SNOW.labelRes())), "mock snow should be displayed");
                require(textVisible(decor, activity.getString(R.string.dashboard_demo)), "mock badge should be displayed");
                View settingsButton = findContentDescription(decor, activity.getString(R.string.dashboard_settings));
                View indicator = decor.findViewById(R.id.weather_refresh_indicator);
                DashboardView dashboard = (DashboardView) activity.findViewById(R.id.dashboard);
                require(indicator.getVisibility() == View.GONE, "demo has no active request");
                dashboard.showRefreshing(true, false);
                require(indicator.isShown() == settings.motionEnabled() && indicator instanceof
                        com.google.android.material.loadingindicator.LoadingIndicator, "official loading indicator visible");
                dashboard.showRefreshing(false, false);
                require(indicator.getVisibility() == View.GONE, "completed request hides loading indicator");
                require(!settingsButton.isShown(), "controls hidden by default");
                dashboard.performLongClick();
                require(settingsButton.isShown(), "long press reveals controls");
                activity.onBackPressed();
                require(!settingsButton.isShown(), "back dismisses controls");
                dashboard.performLongClick();
                require(settingsButton != null && settingsButton.performClick(), "settings button should be actionable");
                require(!textVisible(decor, clock.time(time)), "dashboard should be hidden during settings");
                AppearanceChecks.run(activity);

            } catch (Throwable error) {
                failure.set(error);
            }
        });
        try {
            if (failure.get() != null) throw failure.get();
            AppearanceChecks.verifyLive(this, activity, captureUi);
            runOnMainSync(activity::onBackPressed);
            runOnMainSync(() -> {
                View decor = activity.getWindow().getDecorView();
                if (findContentDescription(decor, activity.getString(R.string.dashboard_settings)) == null
                        || !textVisible(decor, activity.getString(WeatherKind.SNOW.labelRes()))) {
                    failure.set(new AssertionError("back should restore the dashboard"));
                }
            });
            if (failure.get() != null) throw failure.get();
            ReleaseChecks.dialogs(this, activity, captureUi);
            verifyDemoPicker(activity);
        } finally {
            runOnMainSync(activity::finish);
        }
    }

    private void verifyScreenSaver(Context context) throws Throwable {
        SettingsStore settings = new SettingsStore(context);
        boolean portrait = settings.saverPortrait();
        boolean black = settings.saverBlack();
        boolean originalBackground = settings.backgroundEnabled();
        boolean originalSeconds = settings.showSeconds();
        int originalRatio = settings.clockPercent(PanelRatio.SAVER);
        int originalApp = settings.clockPercent(PanelRatio.APP);
        Activity activity = startActivitySync(new Intent(context, ScreenSaverSettingsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            ScreenSaverView preview = activity.findViewById(R.id.saver_preview);
            DashboardView.Panels panels = (DashboardView.Panels) preview.getChildAt(1);
            View decor = activity.getWindow().getDecorView();
            for (boolean vertical : new boolean[]{true, false}) {
                runOnMainSync(() -> activity.findViewById(vertical ? R.id.saver_portrait : R.id.saver_landscape).performClick());
                waitForIdleSync();
                require(new SettingsStore(context).saverPortrait() == vertical, "screen saver orientation saved");
                require((panels.clock.getTop() < panels.weather.getTop()
                        && panels.clock.getBottom() <= panels.weather.getTop()) == vertical, "screen saver panel placement");
                com.google.android.material.slider.Slider slider = activity.findViewById(R.id.panel_ratio_slider);
                int[] center = new int[2];
                for (int index = 0; index < 2; index++) {
                    int value = index == 0 ? 30 : 70;
                    runOnMainSync(() -> slider.setValue(value));
                    waitForIdleSync();
                    require(settings.clockPercent(PanelRatio.SAVER) == value
                            && settings.clockPercent(PanelRatio.APP) == originalApp, "independent saver ratio");
                    center[index] = vertical ? panels.clock.getTop() + panels.clock.getHeight() / 2
                            : panels.clock.getLeft() + panels.clock.getWidth() / 2;
                }
                require(center[0] < center[1], "saver preview responds to split in both orientations");
                if (captureUi) AppearanceChecks.checkUi(this, () -> AppearanceChecks.saveView(activity, decor,
                        vertical ? "ratio-portrait" : "ratio-landscape"));
                runOnMainSync(() -> activity.findViewById(R.id.panel_ratio_reset).performClick());
                waitForIdleSync();
                require(settings.clockPercent(PanelRatio.SAVER) == 55, "saver ratio reset");
                for (boolean dark : new boolean[]{true, false}) {
                    runOnMainSync(() -> activity.findViewById(dark ? R.id.saver_black_style : R.id.saver_live_style).performClick());
                    waitForIdleSync();
                    require(settings.saverBlack() == dark, "screen saver style saved");
                    require(preview.getChildAt(0).isShown() != dark && panels.clock.isShown()
                            && panels.weather.isShown(), "pure black hides only the sky");
                }
            }
            for (WeatherKind kind : WeatherKind.values()) {
                String label = activity.getString(kind.labelRes());
                runOnMainSync(() -> findButton(decor, label).performClick());
                waitForIdleSync();
                require(textVisible(panels.weather, label), "preview of " + label);
            }
            runOnMainSync(() -> findButton(decor, activity.getString(R.string.saver_night)).performClick());
            waitForIdleSync();
            require(textVisible(panels.weather, activity.getString(R.string.dashboard_demo)), "night preview");
            runOnMainSync(preview::performClick);
            waitForIdleSync();
            require(!activity.findViewById(R.id.saver_black_style).isShown() && preview.isShown(), "expand preview");
            runOnMainSync(activity::onBackPressed);
            waitForIdleSync();
            require(activity.findViewById(R.id.saver_black_style).isShown(), "return to editor");
            runOnMainSync(() -> findButton(decor, activity.getString(R.string.saver_current)).performClick());
            waitForIdleSync();
            require(!textVisible(panels.weather, activity.getString(R.string.dashboard_demo)), "current weather restored");
            require(originalBackground == settings.backgroundEnabled() && originalSeconds == settings.showSeconds(),
                    "preview leaves main screen settings unchanged");
        } finally {
            runOnMainSync(activity::finish);
            settings.setSaverPortrait(portrait);
            settings.setSaverBlack(black);
            settings.setClockPercent(PanelRatio.SAVER, originalRatio);
        }
    }

    private void verifyDemoPicker(Activity activity) throws Exception {
        DashboardView dashboard = activity.findViewById(R.id.dashboard);
        java.lang.reflect.Field picker = MainActivity.class.getDeclaredField("demoPicker");
        picker.setAccessible(true);
        String selected = activity.getString(WeatherKind.SNOW.labelRes());
        boolean previousDay = false;
        clickDemoOption(activity, dashboard, picker, selected, false,
                activity.getString(WeatherKind.CLEAR.labelRes()), true, false);
        for (WeatherKind kind : WeatherKind.values()) {
            for (boolean day : new boolean[]{true, false}) {
                String option = activity.getString(kind.labelRes());
                clickDemoOption(activity, dashboard, picker, selected, previousDay, option, day, true);
                require(textVisible(dashboard.weather, activity.getString(kind.labelRes())), option);
                selected = option;
                previousDay = day;
            }
        }
        clickDemoOption(activity, dashboard, picker, selected, previousDay, null, false, true);
        require(!textVisible(dashboard.weather, activity.getString(R.string.dashboard_demo)), "live weather restored");
    }

    private void clickDemoOption(Activity activity, DashboardView dashboard, java.lang.reflect.Field picker,
                                 String previous, boolean previousDay, String option, boolean day, boolean apply) {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnMainSync(() -> {
            try {
                dashboard.performLongClick();
                findContentDescription(dashboard.controls, activity.getString(R.string.dashboard_demo)).performClick();
                DemoPicker editor = (DemoPicker) picker.get(activity);
                android.app.Dialog dialog = editor.dialog;
                View root = dialog.getWindow().getDecorView();
                require(findButton(root, previous).isSelected() && editor.isDay() == previousDay, previous);
                if (option == null) {
                    findButton(root, activity.getString(R.string.demo_live)).performClick();
                    return;
                }
                com.google.android.material.button.MaterialButton period = root.findViewById(
                        day ? R.id.demo_day_button : R.id.demo_night_button);
                period.performClick();
                period.performClick();
                require(period.isChecked(), "one period must stay selected");
                View button = findButton(root, option);
                button.performClick();
                require(dialog.isShowing() && button.isSelected() && editor.isDay() == day, option);
                if (!option.equals(previous)) require(!findButton(root, previous).isSelected(), previous);
                require(textVisible(dashboard.weather, previous), "waits for apply");
                if (apply) findButton(root, activity.getString(R.string.demo_apply)).performClick();
                else dialog.cancel();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        if (failure.get() != null) throw new AssertionError(option, failure.get());
        waitForIdleSync();
    }

    private static View findButton(View root, String label) {
        if (root instanceof android.widget.Button && label.contentEquals(((TextView) root).getText())) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View button = findButton(group.getChildAt(i), label);
                if (button != null) return button;
            }
        }
        return null;
    }

    private static boolean textVisible(View view, String text) {
        if (view.getVisibility() != View.VISIBLE) return false;
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return true;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (textVisible(group.getChildAt(i), text)) return true;
            }
        }
        return false;
    }

    private static View findContentDescription(View view, String label) {
        if (label.contentEquals(view.getContentDescription() == null ? "" : view.getContentDescription())) return view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findContentDescription(group.getChildAt(i), label);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void require(boolean valid, String detail) {
        if (!valid) throw new AssertionError(detail);
    }
}
