package jp.atserver186.clockweather;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

final class BackgroundEffects extends View {
    private static final int MAX_PARTICLES = 90;
    private static final int FRAME_MS = Build.VERSION.SDK_INT <= 23 ? 42 : 33;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Particle[] particles = new Particle[MAX_PARTICLES];
    private final Runnable nextFrame = this::invalidate;
    private final float density;
    private final RadialGradient cloud = softGradient(0xDBDAEA);
    private final RadialGradient blueCloud = softGradient(0xABC9F2);
    private final RadialGradient shadowCloud = softGradient(0x101327);
    private WeatherKind kind = WeatherKind.UNKNOWN;
    private boolean daylight;
    private boolean enabled;
    private boolean moving;
    private boolean running;
    private long resumedAt;
    private long accumulated;

    BackgroundEffects(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        Random random = new Random(73297L);
        for (int i = 0; i < particles.length; i++) {
            particles[i] = new Particle(random.nextFloat(), random.nextFloat(), random.nextFloat(),
                    random.nextFloat());
        }
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void render(WeatherKind kind, boolean daylight, boolean enabled, boolean moving) {
        if (this.kind == kind && this.daylight == daylight && this.enabled == enabled
                && this.moving == moving) return;
        this.kind = kind;
        this.daylight = daylight;
        this.enabled = enabled;
        this.moving = moving;
        if (!moving || !enabled) removeCallbacks(nextFrame);
        invalidate();
    }

    void setRunning(boolean running) {
        if (this.running == running) return;
        this.running = running;
        if (running) {
            resumedAt = SystemClock.uptimeMillis();
            invalidate();
        } else {
            accumulated += SystemClock.uptimeMillis() - resumedAt;
            removeCallbacks(nextFrame);
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        if (!enabled || kind == WeatherKind.UNKNOWN) return;
        float width = getWidth();
        float height = getHeight();
        long elapsed = accumulated;
        if (running) elapsed += SystemClock.uptimeMillis() - resumedAt;
        float time = moving ? (elapsed % 1_800_000L) / 1000f : 0f;

        switch (kind) {
            case CLEAR:
                if (daylight) drawClearClouds(canvas, width, height, time);
                else drawStars(canvas, width, height, time);
                break;
            case RAIN:
            case THUNDER:
                drawClouds(canvas, width, height, time);
                drawRain(canvas, width, height, time);
                break;
            case SNOW:
                drawClouds(canvas, width, height, time);
                drawSnow(canvas, width, height, time);
                break;
            case CLOUD:
                drawClouds(canvas, width, height, time);
                break;
            case FOG:
                drawFog(canvas, width, height, time);
                break;
            default:
                break;
        }
        if (running && moving && isShown() && getWindowVisibility() == VISIBLE) {
            removeCallbacks(nextFrame);
            postDelayed(nextFrame, FRAME_MS);
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(nextFrame);
        super.onDetachedFromWindow();
    }

    private void drawStars(Canvas canvas, float width, float height, float time) {
        paint.setShader(null);
        int count = particleCount(32, 65, width, height);
        for (int i = 0; i < count; i++) {
            Particle star = particles[i];
            float twinkle = .72f + .28f * (float) Math.sin(time * (.55f + star.speed) + star.phase * 12f);
            int alpha = (int) ((75 + star.speed * 160) * twinkle);
            paint.setColor(i % 6 == 0 ? 0xFFE5CFB4 : 0xFFE2E9FF);
            paint.setAlpha(alpha);
            float x = width * star.x;
            float y = height * (.025f + star.y * .79f);
            float radius = density * (.39f + star.size * .83f);
            canvas.drawCircle(x, y, radius, paint);
            if (i == 4 || i == 13 || i == 21) {
                paint.setAlpha(alpha / 2);
                paint.setStrokeWidth(density * .5f);
                canvas.drawLine(x - radius * 2.15f, y, x + radius * 2.15f, y, paint);
                canvas.drawLine(x, y - radius * 2.15f, x, y + radius * 2.15f, paint);
            }
        }
    }

    private void drawClearClouds(Canvas canvas, float width, float height, float time) {
        float drift = driftingX(.85f, time, width, 1.7f);
        softOval(canvas, blueCloud, 51, drift, height * .77f, width * .65f, height * .084f);
        drift = driftingX(.12f, time, width, 1.2f);
        softOval(canvas, cloud, 32, drift, height * .52f, width * .31f, height * .036f);
        softOval(canvas, cloud, 33, drift - width * .13f, height * .57f, width * .30f, height * .040f);
    }

    private void drawClouds(Canvas canvas, float width, float height, float time) {
        float y = kind == WeatherKind.CLOUD ? .22f : .14f;
        float drift = driftingX(.08f, time, width, 1.5f);
        RadialGradient upper = daylight && kind != WeatherKind.THUNDER ? cloud : shadowCloud;
        int alpha = daylight ? 66 : 113;
        softOval(canvas, upper, alpha, drift, height * y, width * .71f, height * .19f);
        softOval(canvas, upper, alpha, drift + width * .32f, height * (y - .09f),
                width * .57f, height * .19f);
        drift = driftingX(.88f, time, width, 1.1f);
        softOval(canvas, daylight ? cloud : blueCloud, 50, drift, height * .69f,
                width * .79f, height * .105f);
        softOval(canvas, shadowCloud, daylight ? 83 : 123, drift - width * .28f,
                height * .86f, width * .72f, height * .185f);
    }

    private void drawFog(Canvas canvas, float width, float height, float time) {
        for (int i = 0; i < 6; i++) {
            float x = driftingX(particles[i].x, time, width, .65f + i * .12f);
            float y = height * (.23f + i * .145f);
            int alpha = daylight ? 79 : 52;
            softOval(canvas, i % 2 == 0 ? cloud : blueCloud, alpha, x, y,
                    width * (.67f + i * .07f), height * (.059f + i * .012f));
        }
    }

    private void drawRain(Canvas canvas, float width, float height, float time) {
        paint.setShader(null);
        paint.setColor(daylight ? 0xFFD6E7F3 : 0xFFBCD0EF);
        paint.setStrokeCap(Paint.Cap.ROUND);
        int count = particleCount(kind == WeatherKind.THUNDER ? 49 : 35, MAX_PARTICLES, width, height);
        float spanY = height + 54f * density;
        float spanX = width + 80f * density;
        for (int i = 0; i < count; i++) {
            Particle drop = particles[i];
            float distance = time * density * (225 + drop.speed * 330);
            float y = (drop.y * spanY + distance) % spanY - 35f * density;
            float x = (drop.x * spanX + distance * .24f) % spanX - 40f * density;
            float length = density * (6 + drop.size * 17);
            paint.setStrokeWidth(density * (.45f + drop.size * .58f));
            paint.setAlpha((int) (35 + 108 * drop.size));
            canvas.drawLine(x, y, x + length * .24f, y + length, paint);
        }
    }

    private void drawSnow(Canvas canvas, float width, float height, float time) {
        paint.setShader(null);
        paint.setColor(0xFFE8F4FF);
        int count = particleCount(31, 72, width, height);
        float span = height + 18f * density;
        for (int i = 0; i < count; i++) {
            Particle flake = particles[i];
            float y = (flake.y * span + time * density * (15 + flake.speed * 32)) % span - 9f * density;
            float drift = (float) Math.sin(time * (.55f + flake.speed * .25f) + flake.phase * 10f);
            float x = flake.x * width + drift * density * (8 + flake.size * 21);
            paint.setAlpha((int) (89 + 127 * flake.size));
            canvas.drawCircle(x, y, density * (.63f + flake.size * 1.72f), paint);
        }
    }

    private int particleCount(int min, int max, float width, float height) {
        return Math.min(max, Math.max(min, (int) (Math.sqrt(width * height) / (12f * density))));
    }

    private float driftingX(float position, float time, float width, float speedDp) {
        return (width * (position + .65f) + time * speedDp * density) % (width * 2.3f) - width * .65f;
    }

    private void softOval(Canvas canvas, RadialGradient shader, int alpha, float x, float y,
                          float radiusX, float radiusY) {
        int save = canvas.save();
        canvas.translate(x, y);
        canvas.scale(radiusX, radiusY);
        paint.setColor(0xFFFFFFFF);
        paint.setAlpha(alpha);
        paint.setShader(shader);
        canvas.drawCircle(0, 0, 1, paint);
        canvas.restoreToCount(save);
        paint.setShader(null);
    }

    private static RadialGradient softGradient(int rgb) {
        return new RadialGradient(0, 0, 1, new int[]{0xFF000000 | rgb, 0x99000000 | rgb, rgb},
                new float[]{0, .52f, 1}, Shader.TileMode.CLAMP);
    }

    private static final class Particle {
        final float x;
        final float y;
        final float size;
        final float speed;
        final float phase;

        Particle(float x, float y, float size, float speed) {
            this.x = x;
            this.y = y;
            this.size = size;
            this.speed = speed;
            this.phase = (x + y) * .5f;
        }
    }
}
