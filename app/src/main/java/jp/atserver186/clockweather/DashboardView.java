package jp.atserver186.clockweather;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.view.LayoutInflater;

final class DashboardView extends ScrollView {
    final ClockPanel clock;
    final WeatherPanel weather;
    final FrostedControls controls;
    private final android.view.GestureDetector gestures;
    private boolean consumeGesture;
    private final View refreshIndicator;
    private final MaterialIcon refreshIcon;
    private final MaterialIcon settingsIcon;
    private final FrameLayout refresh;
    private final FrameLayout settings;
    private final LinearLayout toolbar;
    private final Panels layout;
    private final SettingsStore preferences;
    private Boolean light;

    DashboardView(Context context, Runnable refreshWeather, Runnable openSettings, Runnable openDemo) {
        super(context);
        preferences = new SettingsStore(context);
        setId(R.id.dashboard);
        setFillViewport(true);
        setClipToPadding(false);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        toolbar = new LinearLayout(context);
        toolbar.setGravity(Gravity.CENTER);
        controls = new FrostedControls(context);
        controls.addView(toolbar, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        controls.setOnClickListener(v -> dismissControls());
        controls.setContentDescription(context.getString(R.string.dashboard_close_controls));
        setOnLongClickListener(v -> {
            controls.show();
            if (preferences.motionEnabled()) {
                controls.setAlpha(0f);
                controls.animate().alpha(1f).setDuration(160).start();
            }
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            return true;
        });
        gestures = new android.view.GestureDetector(context, new android.view.GestureDetector.SimpleOnGestureListener() {
            @Override public void onLongPress(android.view.MotionEvent event) {
                if (!isShown() || !isAttachedToWindow()) return;
                android.view.MotionEvent cancel = android.view.MotionEvent.obtain(event);
                cancel.setAction(android.view.MotionEvent.ACTION_CANCEL);
                DashboardView.super.dispatchTouchEvent(cancel);
                cancel.recycle();
                consumeGesture = true;
                performLongClick();
            }
        });
        refreshIcon = new MaterialIcon(context, R.drawable.ic_material_refresh, 12);
        settingsIcon = new MaterialIcon(context, R.drawable.ic_material_settings, 12);
        refresh = addButton(refreshIcon, R.string.dashboard_refresh, refreshWeather);
        refreshIndicator = LayoutInflater.from(context).inflate(R.layout.weather_refresh_indicator, refresh, false);
        // Lollipop dispatches XML visibility changes before the indicator creates its drawable.
        refreshIndicator.setVisibility(GONE);
        settings = addButton(settingsIcon, R.string.dashboard_settings, openSettings);
        MaterialIcon demoIcon = new MaterialIcon(context, R.drawable.ic_material_preview, 12);
        demoIcon.setColorFilter(0xffffffff);
        addButton(demoIcon, R.string.dashboard_demo, openDemo)
                .setBackground(DashboardStyle.button(context, 0xd4313c50, 0xffffffff, 24));

        layout = new Panels(context, refreshIndicator);
        clock = layout.clock;
        weather = layout.weather;
        addView(layout, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) consumeGesture = false;
        gestures.onTouchEvent(event);
        return consumeGesture || super.dispatchTouchEvent(event);
    }

    boolean dismissControls() {
        if (controls.getVisibility() != VISIBLE) return false;
        controls.animate().cancel();
        controls.setAlpha(1f);
        controls.hide();
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        return true;
    }

    private FrameLayout addButton(MaterialIcon icon, int label, Runnable action) {
        FrameLayout button = new FrameLayout(getContext());
        button.addView(icon, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        android.widget.TextView caption = DashboardStyle.text(getContext(), 14, DashboardStyle.MEDIUM);
        caption.setText(label);
        caption.setGravity(Gravity.CENTER);
        caption.setTextColor(label == R.string.dashboard_settings ? 0xff24284b : 0xffffffff);
        caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout.LayoutParams textParams = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        textParams.bottomMargin = dp(8);
        button.addView(caption, textParams);
        button.setContentDescription(getContext().getString(label));
        button.setFocusable(true);
        button.setOnClickListener(view -> {
            if (preferences.hapticsEnabled()) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
            dismissControls();
            action.run();
        });
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(getContext().getString(label));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(110), dp(80), 1f);
        params.setMarginStart(dp(8));
        toolbar.addView(button, params);
        return button;
    }

    void showColors(boolean lightSurface) {
        if (light != null && light == lightSurface) return;
        light = lightSurface;
        int foreground = layout.showColors(lightSurface);
        int fill = 0xd4313c50;
        refreshIcon.setColorFilter(0xffffffff);
        refresh.setBackground(DashboardStyle.button(getContext(), fill, foreground, 24));
        settingsIcon.setColorFilter(lightSurface ? 0xff242d58 : 0xff24284b);
        settings.setBackground(DashboardStyle.button(getContext(), lightSurface ? 0xffc8d2fc : 0xffdce4ff, foreground, 17));
    }

    void showRefreshing(boolean loading, boolean demo) {
        refresh.setEnabled(!loading && !demo);
        refresh.setAlpha(demo ? 0.57f : 1f);
        refresh.setContentDescription(getContext().getString(loading
                ? R.string.dashboard_weather_loading : R.string.dashboard_refresh));
        refreshIndicator.setVisibility(loading && preferences.motionEnabled() ? VISIBLE : GONE);
    }

    void shift(int xDp, int yDp) {
        layout.shift(xDp, yDp, preferences.motionEnabled());
    }

    void setClockPercent(int percent) {
        layout.setClockPercent(percent);
    }

    void stopMotion() {
        layout.stopMotion();
    }

    private int dp(float value) { return DashboardStyle.dp(getContext(), value); }

    /** Content shared by the interactive dashboard and the non-interactive dream. */
    static final class Panels extends ViewGroup {
        final ClockPanel clock;
        final WeatherPanel weather;
        private final View refreshIndicator;
        boolean portrait;
        private boolean sideBySide;
        private int clockPercent = PanelRatio.DEFAULT;
        private int panelWidth;
        private int clockWidth;
        private int barWidth;

        Panels(Context context) {
            this(context, null);
        }

        Panels(Context context, View indicator) {
            super(context);
            setClipChildren(false);
            refreshIndicator = indicator;
            if (indicator != null) addView(indicator);
            addView(clock = new ClockPanel(context));
            addView(weather = new WeatherPanel(context));
        }

        void setClockPercent(int percent) {
            if (clockPercent == percent) return;
            clockPercent = percent;
            requestLayout();
        }

        int showColors(boolean lightSurface) {
            int foreground = lightSurface ? 0xff182445 : 0xfff5f4fe;
            int secondary = lightSurface ? 0xff3d4971 : 0xffdce4f9;
            clock.setColors(foreground, secondary, lightSurface ? foreground : DashboardStyle.SECONDS_COLOR);
            weather.setColors(foreground, secondary);
            return foreground;
        }

        void shift(int xDp, int yDp, boolean animate) {
            float x = dp(xDp);
            float y = dp(yDp);
            if (!animate) {
                stopMotion();
                clock.setTranslationX(x);
                clock.setTranslationY(y);
                weather.setTranslationX(x);
                weather.setTranslationY(y);
                return;
            }
            clock.animate().translationX(x).translationY(y).setDuration(650).start();
            weather.animate().translationX(x).translationY(y).setDuration(650).start();
        }

        void stopMotion() {
            clock.animate().cancel();
            weather.animate().cancel();
        }

        private int dp(float value) { return DashboardStyle.dp(getContext(), value); }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int margin = Math.min(dp(32), Math.max(dp(12), width / 40));
            int available = Math.max(dp(100), width - 2 * margin);
            sideBySide = !portrait && width >= dp(565) && getResources().getConfiguration().fontScale <= 1.42f;
            barWidth = Math.min(available, dp(1072));
            // Only the two usable areas count towards the split, never the outer margins or gutter.
            int usable = barWidth - dp(22);
            clockWidth = sideBySide ? Math.round(usable * clockPercent / 100f) : Math.min(available, dp(570));
            panelWidth = sideBySide ? usable - clockWidth : Math.min(available, dp(495));
            clock.fit(clockWidth, sideBySide);
            int indicatorSize = MeasureSpec.makeMeasureSpec(dp(48), MeasureSpec.EXACTLY);
            if (refreshIndicator != null) refreshIndicator.measure(indicatorSize, indicatorSize);
            measureAt(clock, clockWidth);
            // Preserve a readable layout for the metrics even on a narrow weather side.
            int weatherWidth = Math.max(panelWidth, dp(248 * getResources().getConfiguration().fontScale));
            measureAt(weather, weatherWidth);
            float weatherScale = (float) panelWidth / weatherWidth;
            int minimum = dp(sideBySide ? 32 : 64)
                    + (sideBySide ? Math.max(clock.getMeasuredHeight(), Math.round(weather.getMeasuredHeight() * weatherScale))
                    : clock.getMeasuredHeight() + Math.round(weather.getMeasuredHeight() * weatherScale));
            setMeasuredDimension(width, resolveSize(minimum, heightMeasureSpec));
            float clockScale = 1f;
            if (!sideBySide) {
                int space = Math.max(1, getMeasuredHeight() - dp(64));
                int clockSpace = Math.round(space * clockPercent / 100f);
                clockScale = Math.min(1f, (float) clockSpace / clock.getMeasuredHeight());
                weatherScale = Math.min(weatherScale, (float) (space - clockSpace) / weather.getMeasuredHeight());
            }
            scale(clock, clockScale);
            scale(weather, weatherScale);
        }

        private static void scale(View view, float value) {
            view.setScaleX(value);
            view.setScaleY(value);
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int width = right - left;
            int height = bottom - top;
            int outer = (width - barWidth) / 2;
            int barTop = dp(10);
            if (refreshIndicator != null) place(refreshIndicator, width - outer - dp(48), barTop);
            int contentTop = barTop;
            if (sideBySide) {
                int center = (contentTop + height - dp(12)) / 2;
                boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                int clockLeft = rtl ? outer + panelWidth + dp(22) : outer;
                int panelLeft = rtl ? outer : outer + clockWidth + dp(22);
                place(clock, clockLeft, center - clock.getMeasuredHeight() / 2);
                place(weather, panelLeft + (panelWidth - weather.getMeasuredWidth()) / 2,
                        center - weather.getMeasuredHeight() / 2);
            } else {
                int space = Math.max(1, height - dp(64));
                int clockSpace = Math.round(space * clockPercent / 100f);
                place(clock, (width - clockWidth) / 2, dp(22) + (clockSpace - clock.getMeasuredHeight()) / 2);
                place(weather, (width - weather.getMeasuredWidth()) / 2, dp(42) + clockSpace
                        + (space - clockSpace - weather.getMeasuredHeight()) / 2);
            }
        }

        private void measureAt(View view, int width) {
            view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        }

        private void place(View view, int left, int top) {
            view.layout(left, top, left + view.getMeasuredWidth(), top + view.getMeasuredHeight());
        }
    }
}
