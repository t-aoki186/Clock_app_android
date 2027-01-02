package jp.atserver186.clockweather;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;

/** One live scene for both the system dream and its scaled settings preview. */
final class ScreenSaverView extends ViewGroup {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SettingsStore settings;
    private final WeatherRepository repository;
    private final BackgroundImages images;
    private final BackgroundView sky;
    private final DashboardView.Panels panels;
    private final Point display = new Point();
    private final Rect frame = new Rect();
    private final Paint bezel = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Runnable clockTick = this::tick;
    private final BroadcastReceiver timeChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            configureClock();
            lastMinute = -1;
            tick();
        }
    };
    private Region region;
    private WeatherSnapshot forecast;
    private boolean running;
    private boolean preview;
    private boolean black;
    private boolean demo;
    private boolean daylight;
    private long lastMinute = -1;
    private float scale;
    private float rotation;

    ScreenSaverView(Context context) {
        this(context, new SettingsStore(context), false);
    }

    @SuppressWarnings("deprecation")
    ScreenSaverView(Context context, SettingsStore settings, boolean preview) {
        super(context);
        this.settings = settings;
        this.preview = preview;
        repository = new WeatherRepository(context);
        images = new BackgroundImages(context);
        sky = new BackgroundView(context, images);
        panels = new DashboardView.Panels(context);
        addView(sky);
        addView(panels);
        setBackgroundColor(Color.BLACK);
        setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
        if (preview) {
            bezel.setColor(0xff282e38);
            bezel.setStyle(Paint.Style.STROKE);
            bezel.setStrokeWidth(dp(10));
            WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
            wm.getDefaultDisplay().getRealSize(display);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View view, Outline outline) {
                    if (frame.isEmpty()) outline.setEmpty();
                    else outline.setRoundRect(frame, Math.min(dp(18), frame.width() / 10f));
                }
            });
            setClipToOutline(true);
        }
    }

    void showPreviewWeather(WeatherKind kind, boolean day) {
        demo = kind != null;
        repository.setMock(kind, day);
    }

    void setExpanded(boolean expanded) {
        preview = !expanded;
        setClipToOutline(preview);
        requestLayout();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent event) {
        // Tapping the preview (including its weather attribution) toggles full screen.
        return true;
    }

    @Override protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        if (preview) {
            float radius = Math.min(dp(18), frame.width() / 10f);
            canvas.drawRoundRect(frame.left, frame.top, frame.right, frame.bottom, radius, radius, bezel);
        }
    }

    void start() {
        if (running) return;
        running = true;
        region = settings.region();
        panels.clock.applyFonts(settings);
        panels.weather.applyFonts(settings, false);
        configureClock();
        IntentFilter filter = new IntentFilter(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(Intent.ACTION_DATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            getContext().registerReceiver(timeChanges, filter, Context.RECEIVER_NOT_EXPORTED);
        } else getContext().registerReceiver(timeChanges, filter);
        repository.setRegion(region);
        repository.setIntervalMinutes(settings.refreshMinutes());
        applyStyle();
        repository.setListener(this::weatherChanged);
        repository.start();
    }

    void stop() {
        if (!running) return;
        running = false;
        getContext().unregisterReceiver(timeChanges);
        main.removeCallbacks(clockTick);
        repository.setListener(null);
        repository.stop();
        sky.setRunning(false);
        panels.stopMotion();
    }

    void release() {
        stop();
        repository.dispose();
        sky.release();
        images.close();
    }

    private void configureClock() {
        panels.clock.configure(settings.clockZone(), settings.use24Hour(), settings.showSeconds(), settings.showDate());
    }

    void applyRatio() {
        panels.setClockPercent(settings.clockPercent(PanelRatio.SAVER));
    }

    void applyStyle() {
        applyRatio();
        panels.portrait = settings.saverPortrait();
        black = settings.saverBlack();
        updateColors();
        sky.setRunning(running && !black && settings.motionEnabled());
        sky.setVisibility(black ? GONE : VISIBLE);
        lastMinute = -1;
        if (running) tick();
        requestLayout();
    }

    private void updateColors() {
        panels.showColors(!black && !demo && !settings.backgroundEnabled() && !settings.darkMode(getContext()));
    }

    private void weatherChanged(WeatherSnapshot snapshot, boolean loading, boolean failed) {
        updateColors();
        forecast = snapshot;
        lastMinute = -1;
        tick();
        panels.weather.update(region, snapshot, loading, failed, settings.fahrenheit(), daylight, demo);
    }

    private void tick() {
        main.removeCallbacks(clockTick);
        long now = System.currentTimeMillis();
        panels.clock.tick(now);
        long minute = now / 60_000L;
        if (lastMinute != minute) {
            lastMinute = minute;
            daylight = WeatherSnapshot.daylight(forecast, region, now);
            if (!black) {
                sky.render(forecast == null ? WeatherKind.UNKNOWN : forecast.kind, daylight,
                        demo || settings.backgroundEnabled(), demo || settings.autoBackground(),
                        settings.motionEnabled() && settings.animationsEnabled(),
                        settings.brightness(), settings.darkMode(getContext()));
            }
            panels.weather.setDaylight(daylight);
            if (settings.burnIn()) {
                int x = (int) (minute % 3 - 1) * 4;
                int y = (int) (minute / 3 % 3 - 1) * 4;
                panels.shift(x, y, settings.motionEnabled());
            }
        }
        main.postDelayed(clockTick, ClockFormats.nextTickDelay(now, settings.showSeconds()));
    }

    private int dp(int value) { return DashboardStyle.dp(getContext(), value); }
    private static int exact(int value) { return MeasureSpec.makeMeasureSpec(value, MeasureSpec.EXACTLY); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int w = MeasureSpec.getSize(widthSpec);
        int h = MeasureSpec.getSize(heightSpec);
        setMeasuredDimension(w, h);
        int x = preview ? display.x : w;
        int y = preview ? display.y : h;
        int small = Math.max(1, Math.min(x, y));
        int large = Math.max(1, Math.max(x, y));
        int width = panels.portrait ? small : large;
        int height = panels.portrait ? large : small;
        // Some hosts ignore the requested window orientation. Rotate the whole scene only then.
        rotation = preview || w == h || (w < h) == panels.portrait ? 0 : panels.portrait ? 90 : -90;
        scale = preview ? Math.min((float) w / width, (float) h / height) : 1f;
        int left = preview ? Math.round((w - width * scale) / 2) : 0;
        int top = preview ? Math.round((h - height * scale) / 2) : 0;
        frame.set(left, top, w - left, h - top);
        if (preview) invalidateOutline();
        sky.measure(exact(width), exact(height));

        // A dream cannot scroll. Keep the weather legible even on short displays or at large font scales.
        int panelWidth = Math.max(width, dp(panels.portrait ? 320 : 565));
        panels.measure(exact(panelWidth), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
        float fit = Math.min((float) width / panelWidth, (float) height / panels.getMeasuredHeight());
        if (fit >= 1f) panels.measure(exact(width), exact(height));
        setTransform(sky, scale);
        setTransform(panels, scale * Math.min(1f, fit));
    }

    private void setTransform(View child, float size) {
        child.setRotation(rotation);
        child.setScaleX(size);
        child.setScaleY(size);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            int left = (getWidth() - child.getMeasuredWidth()) / 2;
            int top = (getHeight() - child.getMeasuredHeight()) / 2;
            child.layout(left, top, left + child.getMeasuredWidth(), top + child.getMeasuredHeight());
        }
    }
}
