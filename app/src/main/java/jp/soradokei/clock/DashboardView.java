package jp.soradokei.clock;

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
    private final View refreshIndicator;
    private final MaterialIcon refreshIcon;
    private final MaterialIcon settingsIcon;
    private final FrameLayout refresh;
    private final FrameLayout settings;
    private final LinearLayout toolbar;
    private final Layout layout;
    private Boolean light;
    private boolean dark;

    DashboardView(Context context, Runnable refreshWeather, Runnable openSettings) {
        super(context);
        setId(R.id.dashboard);
        setFillViewport(true);
        setClipToPadding(false);
        setVerticalScrollBarEnabled(false);
        setOverScrollMode(OVER_SCROLL_IF_CONTENT_SCROLLS);
        toolbar = new LinearLayout(context);
        toolbar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        refreshIcon = new MaterialIcon(context, R.drawable.ic_material_refresh, 12);
        settingsIcon = new MaterialIcon(context, R.drawable.ic_material_settings, 12);
        refresh = addButton(refreshIcon, R.string.dashboard_refresh, refreshWeather);
        refreshIndicator = LayoutInflater.from(context).inflate(R.layout.weather_refresh_indicator, refresh, false);
        // Lollipop dispatches XML visibility changes before the indicator creates its drawable.
        refreshIndicator.setVisibility(GONE);
        refresh.addView(refreshIndicator);
        settings = addButton(settingsIcon, R.string.dashboard_settings, openSettings);

        clock = new ClockPanel(context);
        weather = new WeatherPanel(context);
        layout = new Layout(context);
        layout.addView(toolbar);
        layout.addView(clock);
        layout.addView(weather);
        addView(layout, new ScrollView.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    private FrameLayout addButton(MaterialIcon icon, int label, Runnable action) {
        FrameLayout button = new FrameLayout(getContext());
        button.addView(icon, new FrameLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        button.setContentDescription(getContext().getString(label));
        button.setFocusable(true);
        button.setOnClickListener(view -> action.run());
        if (android.os.Build.VERSION.SDK_INT >= 26) button.setTooltipText(getContext().getString(label));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(dp(48), dp(48));
        params.setMarginStart(dp(8));
        toolbar.addView(button, params);
        return button;
    }

    void showColors(boolean lightSurface, boolean darkMode) {
        if (light != null && light == lightSurface && dark == darkMode) return;
        light = lightSurface;
        dark = darkMode;
        int foreground = lightSurface ? 0xff182445 : 0xfff5f4fe;
        int secondary = lightSurface ? 0xff3d4971 : 0xffdce4f9;
        int accent = lightSurface ? 0xff424d91 : darkMode ? 0xffded3ff : 0xffffe1ac;
        int fill = lightSurface ? 0xffe3e8fb : 0x30141938;
        int card = lightSurface ? 0xffe9edfc : 0xcc414650;
        refreshIcon.setColorFilter(foreground);
        refresh.setBackground(DashboardStyle.button(getContext(), fill, foreground, 24));
        settingsIcon.setColorFilter(lightSurface ? 0xff242d58 : 0xff24284b);
        settings.setBackground(DashboardStyle.button(getContext(), lightSurface ? 0xffc8d2fc : 0xffdce4ff, foreground, 17));
        clock.setColors(foreground, secondary, accent);
        weather.setColors(foreground, secondary, card);
    }

    void showRefreshing(boolean loading, boolean demo) {
        refresh.setEnabled(!loading && !demo);
        refresh.setAlpha(demo ? 0.57f : 1f);
        refresh.setContentDescription(getContext().getString(loading
                ? R.string.dashboard_weather_loading : R.string.dashboard_refresh));
        refreshIcon.setVisibility(loading ? GONE : VISIBLE);
        refreshIndicator.setVisibility(loading ? VISIBLE : GONE);
    }

    void shift(int xDp, int yDp) {
        float x = dp(xDp);
        float y = dp(yDp);
        clock.animate().translationX(x).translationY(y).setDuration(650).start();
        weather.animate().translationX(x).translationY(y).setDuration(650).start();
    }

    void stopMotion() {
        clock.animate().cancel();
        weather.animate().cancel();
    }

    private int dp(float value) { return DashboardStyle.dp(getContext(), value); }

    private final class Layout extends ViewGroup {
        private boolean sideBySide;
        private int panelWidth;
        private int clockWidth;
        private int barWidth;

        Layout(Context context) {
            super(context);
            setClipChildren(false);
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int margin = Math.min(dp(32), Math.max(dp(12), width / 40));
            int available = Math.max(dp(100), width - 2 * margin);
            sideBySide = width >= dp(565) && getResources().getConfiguration().fontScale <= 1.42f;
            barWidth = Math.min(available, dp(1072));
            panelWidth = sideBySide ? (int) (barWidth * 0.45f)
                    : Math.min(available, dp(495));
            clockWidth = sideBySide ? barWidth - panelWidth - dp(22) : Math.min(available, dp(570));
            clock.fit(clockWidth, sideBySide);
            measureAt(toolbar, barWidth);
            measureAt(clock, clockWidth);
            measureAt(weather, panelWidth);
            int minimum = dp(sideBySide ? 59 : 104) + toolbar.getMeasuredHeight()
                    + (sideBySide ? Math.max(clock.getMeasuredHeight(), weather.getMeasuredHeight())
                    : clock.getMeasuredHeight() + weather.getMeasuredHeight());
            setMeasuredDimension(width, resolveSize(minimum, heightMeasureSpec));
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int width = right - left;
            int height = bottom - top;
            int outer = (width - barWidth) / 2;
            int barTop = dp(10);
            place(toolbar, outer, barTop);
            int contentTop = barTop + toolbar.getMeasuredHeight();
            if (sideBySide) {
                int center = (contentTop + height - dp(12)) / 2;
                boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
                int clockLeft = rtl ? outer + panelWidth + dp(22) : outer;
                int panelLeft = rtl ? outer : outer + clockWidth + dp(22);
                place(clock, clockLeft, center - clock.getMeasuredHeight() / 2);
                place(weather, panelLeft, center - weather.getMeasuredHeight() / 2);
            } else {
                int extra = height - contentTop - clock.getMeasuredHeight() - weather.getMeasuredHeight() - dp(65);
                extra = Math.max(0, extra);
                int clockTop = contentTop + dp(20) + (int) (extra * 0.43f);
                int panelTop = clockTop + clock.getMeasuredHeight() + dp(21) + (int) (extra * 0.39f);
                place(clock, (width - clockWidth) / 2, clockTop);
                place(weather, (width - panelWidth) / 2, panelTop);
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
