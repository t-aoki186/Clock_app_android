package jp.atserver186.clockweather;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

/** Scale a dashboard or a real RemoteViews layout into the settings card, without network access. */
@android.annotation.SuppressLint("ViewConstructor") // Only created by SettingsScreen with the current weather.
final class PanelRatioPreview extends ViewGroup {
    private static final int WIDGET_WIDTH = 360;
    private static final int WIDGET_HEIGHT = 124;
    private final SettingsStore settings;
    private final WeatherSnapshot forecast;
    private final Region region;
    private final DashboardView.Panels panels;
    private final View dashboard;
    private ClockWidgets.WeatherImage widgetWeather;

    PanelRatioPreview(Activity activity, SettingsStore settings, PanelRatio target, WeatherSnapshot snapshot) {
        super(activity);
        this.settings = settings;
        setId(R.id.panel_ratio_preview);
        setSaveFromParentEnabled(false);
        setContentDescription(activity.getString(R.string.panel_ratio_preview));
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        region = settings.region();
        long now = System.currentTimeMillis();
        forecast = snapshot != null ? snapshot : WeatherSnapshot.mock(WeatherKind.CLEAR, true, region.zoneId, now);
        boolean day = forecast.isDay(now);
        BackgroundPalette colors = BackgroundPalette.forWeather(forecast.kind, day);
        GradientDrawable background = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{colors.top, colors.middle, colors.horizon});
        background.setCornerRadius(dp(15));
        setBackground(background);
        setClipToOutline(true);
        dashboard = activity.findViewById(R.id.dashboard);
        if (target == PanelRatio.APP) {
            panels = new DashboardView.Panels(activity);
            panels.showColors(false);
            panels.clock.configure(settings.clockZone(), settings.use24Hour(), settings.showSeconds(), settings.showDate());
            panels.clock.applyFonts(settings);
            panels.clock.tick(now);
            panels.weather.applyFonts(settings, false);
            panels.weather.update(region, forecast, false, false, settings.fahrenheit(), day, forecast.isSample());
            addView(panels);
        } else {
            panels = null;
        }
        refresh();
    }

    void refresh() {
        // The weather image is independent of the split. Only rebuild it after font changes.
        if (panels == null) {
            widgetWeather = ClockWidgets.drawWeather(getContext(), settings, region, forecast,
                    forecast.isDay(System.currentTimeMillis()));
        }
        applyRatio();
    }

    void applyRatio() {
        if (panels != null) {
            panels.setClockPercent(settings.clockPercent(PanelRatio.APP));
        } else {
            removeAllViews();
            addView(ClockWidgets.dashboard(getContext(), ClockWidgets.Combined.class, settings,
                    widgetWeather, WIDGET_WIDTH, WIDGET_HEIGHT).apply(getContext(), this));
        }
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        // Suppress clicks on the preview widget and the weather attribution.
        return true;
    }

    private int dp(int value) { return DashboardStyle.dp(getContext(), value); }

    private static int exact(int size) { return MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        int screenHeight = dashboard.getHeight() - dashboard.getPaddingTop() - dashboard.getPaddingBottom();
        if (screenHeight <= 0) screenHeight = getResources().getDisplayMetrics().heightPixels;
        int height = Math.max(dp(82), Math.min(Math.min(dp(154), width / 3), Math.round(screenHeight * .37f)));
        setMeasuredDimension(width, height);
        View scene = getChildAt(0);
        if (panels == null) {
            scene.measure(exact(dp(WIDGET_WIDTH)), exact(dp(WIDGET_HEIGHT)));
        } else {
            int screen = dashboard.getWidth() - dashboard.getPaddingLeft() - dashboard.getPaddingRight();
            if (screen <= 0) screen = getResources().getDisplayMetrics().widthPixels;
            scene.measure(exact(screen), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }
        float scale = Math.min((float) width / scene.getMeasuredWidth(), (float) height / scene.getMeasuredHeight());
        scene.setScaleX(scale);
        scene.setScaleY(scale);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        View scene = getChildAt(0);
        int x = (getWidth() - scene.getMeasuredWidth()) / 2;
        int y = (getHeight() - scene.getMeasuredHeight()) / 2;
        scene.layout(x, y, x + scene.getMeasuredWidth(), y + scene.getMeasuredHeight());
    }
}
