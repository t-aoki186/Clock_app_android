package jp.atserver186.clockweather;

import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class BackgroundChecks {
    private BackgroundChecks() { }

    static void run(Instrumentation instrumentation, Context context) throws Exception {
        File directory = File.createTempFile("background-check", "", context.getCacheDir());
        require(directory.delete() && directory.mkdir(), "Cannot create isolated image directory");
        Context isolated = new ContextWrapper(context) {
            @Override public Context getApplicationContext() { return this; }
            @Override public File getFilesDir() { return directory; }
        };

        BackgroundImages images = new BackgroundImages(isolated);
        BackgroundImages restored = new BackgroundImages(isolated);
        try {
            checkScenes(instrumentation, isolated, images);
            checkImages(directory, images, restored);
        } finally {
            images.close();
            result(restored::resetAll);
            restored.close();
            new File(directory, "common.png").delete();
            new File(directory, "rain.png").delete();
            new File(directory, "backgrounds").delete();
            directory.delete();
        }
    }

    private static void checkScenes(Instrumentation instrumentation, Context context, BackgroundImages images) {
        AtomicReference<AssertionError> error = new AtomicReference<>();
        instrumentation.runOnMainSync(() -> {
            BackgroundView view = new BackgroundView(context, images);
            Bitmap picture = Bitmap.createBitmap(240, 360, Bitmap.Config.ARGB_8888);
            try {
                view.measure(exact(240), exact(360));
                view.layout(0, 0, 240, 360);
                Set<Integer> signatures = new HashSet<>();
                for (WeatherKind kind : WeatherKind.values()) {
                    for (boolean day : new boolean[]{true, false}) {
                        view.render(kind, day, true, true, false, 85, false);
                        int signature = fingerprint(view, picture, kind + " day=" + day);
                        require(signatures.add(signature), "Duplicate sky for " + kind + " day=" + day);
                    }
                }
                require(signatures.size() == 14, "Expected 14 sky patterns");

                view.render(WeatherKind.CLEAR, true, true, false, false, 100, false);
                int fixed = fingerprint(view, picture, "fixed daylight");
                view.render(WeatherKind.THUNDER, false, true, false, false, 100, false);
                require(fixed == fingerprint(view, picture, "fixed after weather change"),
                        "Fixed sky changes with weather");

                view.render(WeatherKind.SNOW, true, false, true, true, 100, false);
                fingerprint(view, picture, "background disabled in light theme");
                int lightColor = picture.getPixel(60, 60);
                require(Color.red(lightColor) > 220, "Light display did not replace disabled background");
                view.render(WeatherKind.CLEAR, true, false, true, true, 100, true);
                fingerprint(view, picture, "background disabled in dark theme");
                require(Color.red(picture.getPixel(60, 60)) < 50,
                        "Dark display did not replace disabled background");
            } catch (AssertionError failure) {
                error.set(failure);
            } finally {
                view.release();
                picture.recycle();
            }
        });
        if (error.get() != null) throw error.get();
    }

    private static void checkImages(File directory, BackgroundImages images, BackgroundImages restored)
            throws Exception {
        String rain = BackgroundImages.slot(WeatherKind.RAIN, true);
        File red = new File(directory, "common.png");
        File blue = new File(directory, "rain.png");
        makeImage(red, Color.RED);
        makeImage(blue, Color.BLUE);

        require(result(callback -> images.save(BackgroundImages.COMMON, Uri.fromFile(red), callback)),
                "Cannot import common background");
        require(result(callback -> images.save(rain, Uri.fromFile(blue), callback)),
                "Cannot import specific background");
        require(new File(directory, "backgrounds/rain_day.jpg").isFile(), "Image was not persisted");
        images.close();

        Bitmap specific = image(callback -> restored.loadWithCommon(rain, callback));
        require(specific != null && Color.blue(specific.getPixel(10, 10)) > 200,
                "Specific background did not override common background");
        Bitmap fallback = image(callback -> restored.loadWithCommon(
                BackgroundImages.slot(WeatherKind.FOG, false), callback));
        require(fallback != null && Color.red(fallback.getPixel(10, 10)) > 200,
                "Common background fallback missing");

        require(result(callback -> restored.reset(rain, callback)) && !restored.has(rain)
                        && restored.has(BackgroundImages.COMMON),
                "Resetting one background affected other backgrounds");
        require(result(restored::resetAll) && !restored.has(BackgroundImages.COMMON),
                "Resetting all backgrounds left the common background");
    }

    private static int exact(int pixels) {
        return View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY);
    }

    private static int fingerprint(BackgroundView view, Bitmap picture, String scene) {
        picture.eraseColor(Color.TRANSPARENT);
        view.draw(new Canvas(picture));
        int result = 0;
        for (int y = 15; y < 360; y += 30) {
            for (int x = 15; x < 240; x += 30) {
                int pixel = picture.getPixel(x, y);
                // Lollipop's software Canvas can round layered gradient alpha down slightly.
                if (Color.alpha(pixel) < 250) {
                    throw new AssertionError("Sky coverage for " + scene + " at " + x + "," + y
                            + " was #" + Integer.toHexString(pixel));
                }
                result = 31 * result + pixel;
            }
        }
        return result;
    }

    private static void makeImage(File file, int color) throws Exception {
        Bitmap bitmap = Bitmap.createBitmap(80, 50, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        try (FileOutputStream output = new FileOutputStream(file)) {
            require(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output), "Cannot create image fixture");
        } finally {
            bitmap.recycle();
        }
    }

    private static boolean result(ResultJob job) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<Boolean> value = new AtomicReference<>();
        job.start(success -> {
            value.set(success);
            ready.countDown();
        });
        require(ready.await(10, TimeUnit.SECONDS), "Image operation timed out");
        return Boolean.TRUE.equals(value.get());
    }

    private static Bitmap image(ImageJob job) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        AtomicReference<Bitmap> value = new AtomicReference<>();
        job.start(bitmap -> {
            value.set(bitmap);
            ready.countDown();
        });
        require(ready.await(10, TimeUnit.SECONDS), "Image read timed out");
        return value.get();
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private interface ResultJob { void start(BackgroundImages.ResultListener callback); }
    private interface ImageJob { void start(BackgroundImages.ImageListener callback); }
}
