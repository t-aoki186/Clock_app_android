package jp.soradokei.clock;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

public final class BackgroundView extends FrameLayout {
    private final BackgroundImages images;
    private final SkyLayer sky;
    private final BackgroundEffects effects;
    private final ContrastLayer contrast;
    private WeatherKind kind;
    private boolean daylight;
    private boolean show;
    private boolean auto;
    private boolean animate;
    private int brightness;
    private boolean darkTheme;
    private boolean running;
    private boolean released;
    private boolean hasImage;
    private long imageVersion = -1;
    private int request;

    public BackgroundView(Context context, BackgroundImages images) {
        super(context);
        this.images = images;
        sky = new SkyLayer(context);
        effects = new BackgroundEffects(context);
        contrast = new ContrastLayer(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        addView(sky, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(effects, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        addView(contrast, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
    }

    public void render(WeatherKind kind, boolean daylight, boolean show, boolean auto,
                       boolean animate, int brightness, boolean darkTheme) {
        if (released) return;
        if (kind == null) kind = WeatherKind.UNKNOWN;
        long version = images.version();
        boolean showChanged = this.kind == null || this.show != show;
        boolean loadSky = showChanged || this.auto != auto || this.darkTheme != darkTheme
                || (auto && (this.kind != kind || this.daylight != daylight)) || imageVersion != version;
        this.kind = kind;
        this.daylight = daylight;
        this.show = show;
        this.auto = auto;
        this.animate = animate;
        this.brightness = brightness;
        this.darkTheme = darkTheme;
        imageVersion = version;

        if (loadSky) loadSky(showChanged);
        applyEffects();
    }

    public void setRunning(boolean running) {
        if (released || this.running == running) return;
        this.running = running;
        effects.setRunning(running);
        if (!running) sky.settle();
    }

    public void release() {
        setRunning(false);
        released = true;
        request++;
        sky.clear();
    }

    private void loadSky(boolean immediate) {
        int id = ++request;
        WeatherKind skyKind = auto ? kind : WeatherKind.UNKNOWN;
        boolean skyDaylight = auto ? daylight : !darkTheme;
        if (!show) {
            setSky(new Scene(skyKind, skyDaylight, false, darkTheme, null), immediate);
            return;
        }

        String slot = auto ? BackgroundImages.slot(kind, daylight) : BackgroundImages.COMMON;
        if (!images.has(slot) && !images.has(BackgroundImages.COMMON)) {
            setSky(new Scene(skyKind, skyDaylight, true, darkTheme, null), immediate);
            return;
        }
        if (sky.current == null || !sky.current.enabled) {
            setSky(new Scene(skyKind, skyDaylight, true, darkTheme, null), true);
        }
        images.loadWithCommon(slot, bitmap -> {
            if (request != id || released) return;
            setSky(new Scene(skyKind, skyDaylight, true, darkTheme, bitmap), false);
        });
    }

    private void setSky(Scene scene, boolean immediate) {
        hasImage = scene.image != null;
        sky.show(scene, running && !immediate);
        applyEffects();
    }

    private void applyEffects() {
        effects.render(kind, daylight, show && (animate || (auto && !hasImage)), animate);
        contrast.render(show, hasImage || sky.isFadingFromImage(), brightness);
    }

    private final class SkyLayer extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final ValueAnimator fade = ValueAnimator.ofFloat(0f, 1f);
        private Scene current;
        private Scene previous;
        private float fraction = 1f;

        SkyLayer(Context context) {
            super(context);
            fade.setDuration(490);
            fade.setInterpolator(new DecelerateInterpolator());
            fade.addUpdateListener(value -> {
                fraction = value.getAnimatedFraction();
                if (fraction >= 1f && previous != null) {
                    previous = null;
                    applyEffects();
                }
                invalidate();
            });
        }

        void show(Scene scene, boolean transition) {
            if (current != null && current.matches(scene)) return;
            fade.cancel();
            previous = transition ? current : null;
            current = scene;
            scene.resize(getWidth(), getHeight());
            fraction = previous == null ? 1f : 0f;
            if (previous != null) fade.start();
            invalidate();
        }

        void settle() {
            fade.cancel();
            previous = null;
            fraction = 1f;
            applyEffects();
            invalidate();
        }

        void clear() {
            settle();
            current = null;
        }

        boolean isFadingFromImage() {
            return previous != null && previous.image != null;
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            if (current != null) current.resize(width, height);
            if (previous != null) previous.resize(width, height);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (current == null) return;
            if (previous != null) previous.draw(canvas, paint, 255);
            current.draw(canvas, paint, Math.round(255f * fraction));
        }
    }

    private static final class Scene {
        final WeatherKind kind;
        final boolean daylight;
        final boolean enabled;
        final boolean darkTheme;
        final Bitmap image;
        private final RectF imageBounds = new RectF();
        private LinearGradient gradient;
        private RadialGradient glow;

        Scene(WeatherKind kind, boolean daylight, boolean enabled, boolean darkTheme, Bitmap image) {
            this.kind = kind;
            this.daylight = daylight;
            this.enabled = enabled;
            this.darkTheme = darkTheme;
            this.image = image;
        }

        boolean matches(Scene other) {
            return kind == other.kind && daylight == other.daylight && enabled == other.enabled
                    && darkTheme == other.darkTheme && image == other.image;
        }

        void resize(int width, int height) {
            if (width == 0 || height == 0 || !enabled) return;
            if (image != null) {
                float scale = Math.max((float) width / image.getWidth(), (float) height / image.getHeight());
                float halfWidth = image.getWidth() * scale * .5f;
                float halfHeight = image.getHeight() * scale * .5f;
                float centerX = width * .5f;
                float centerY = height * .5f;
                imageBounds.set(centerX - halfWidth, centerY - halfHeight,
                        centerX + halfWidth, centerY + halfHeight);
                return;
            }
            BackgroundPalette palette = BackgroundPalette.forWeather(kind, daylight);
            gradient = new LinearGradient(width * .11f, 0, width * .77f, height,
                    new int[]{palette.top, palette.middle, palette.horizon},
                    new float[]{0, .57f, 1}, Shader.TileMode.CLAMP);
            boolean sunny = kind == WeatherKind.CLEAR && daylight;
            float glowY = sunny ? .18f : .79f;
            float radius = Math.max(width, height) * (sunny ? .46f : .69f);
            glow = new RadialGradient(width * (sunny ? .86f : .69f), height * glowY, radius,
                    new int[]{0x6B000000 | palette.glow, 0x24000000 | palette.glow, palette.glow},
                    new float[]{0, .52f, 1}, Shader.TileMode.CLAMP);
        }

        void draw(Canvas canvas, Paint paint, int alpha) {
            if (alpha == 0) return;
            if (!enabled) {
                paint.setShader(null);
                paint.setColor(darkTheme ? 0xFF15141E : 0xFFF4F0F9);
                paint.setAlpha(alpha);
                canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
                return;
            }
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(alpha);
            if (image != null) {
                paint.setShader(null);
                canvas.drawBitmap(image, null, imageBounds, paint);
                return;
            }
            if (gradient == null) return;
            paint.setShader(gradient);
            canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
            paint.setShader(glow);
            canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), paint);
            paint.setShader(null);
        }
    }

    private static final class ContrastLayer extends View {
        private final Paint paint = new Paint();
        private boolean enabled;
        private boolean photo;
        private int brightness;

        ContrastLayer(Context context) {
            super(context);
        }

        void render(boolean enabled, boolean photo, int brightness) {
            if (this.enabled == enabled && this.photo == photo && this.brightness == brightness) return;
            this.enabled = enabled;
            this.photo = photo;
            this.brightness = Math.max(0, Math.min(100, brightness));
            updateGradient(getHeight());
            invalidate();
        }

        @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
            updateGradient(height);
        }

        private void updateGradient(int height) {
            if (!enabled || height == 0) return;
            int dim = Math.round((100 - brightness) * .9f);
            int top = (photo ? 157 : 62) + dim;
            int middle = (photo ? 155 : 64) + dim;
            int bottom = (photo ? 164 : 101) + dim;
            paint.setShader(new LinearGradient(0, 0, 0, height,
                    new int[]{top << 24, middle << 24, bottom << 24},
                    new float[]{0, .49f, 1}, Shader.TileMode.CLAMP));
        }

        @Override protected void onDraw(Canvas canvas) {
            if (enabled) canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }
}
