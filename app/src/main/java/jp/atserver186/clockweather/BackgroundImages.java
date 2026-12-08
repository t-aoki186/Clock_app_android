package jp.atserver186.clockweather;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.AtomicFile;
import android.util.LruCache;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public final class BackgroundImages {
    public static final String COMMON = "common";
    private static final int MAX_EDGE = 1920;
    private static final long MAX_IMPORT_BYTES = 64L * 1024 * 1024;
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor();
    private static final AtomicLong VERSION = new AtomicLong();
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return bitmap.getByteCount();
        }
    };

    public interface ImageListener { void onImage(Bitmap image); }
    public interface ResultListener { void onResult(boolean success); }

    private final ContentResolver resolver;
    private final File directory;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean closed;

    public BackgroundImages(Context context) {
        Context application = context.getApplicationContext();
        resolver = application.getContentResolver();
        directory = new File(application.getFilesDir(), "backgrounds");
    }

    public static String slot(WeatherKind kind, boolean daylight) {
        return kind.name().toLowerCase(Locale.ROOT) + (daylight ? "_day" : "_night");
    }

    public boolean has(String slot) {
        File file = file(slot);
        return file.exists() || new File(file.getPath() + ".bak").exists();
    }

    public void load(String slot, ImageListener callback) {
        load(slot, false, callback);
    }

    void loadWithCommon(String slot, ImageListener callback) {
        load(slot, true, callback);
    }

    private void load(String slot, boolean commonFallback, ImageListener callback) {
        if (closed) return;
        DISK.execute(() -> {
            Bitmap bitmap = read(slot);
            if (bitmap == null && commonFallback && !COMMON.equals(slot)) bitmap = read(COMMON);
            Bitmap result = bitmap;
            deliver(() -> callback.onImage(result));
        });
    }

    public void save(String slot, Uri uri, ResultListener callback) {
        if (closed) return;
        DISK.execute(() -> {
            boolean success = saveImage(slot, uri);
            deliver(() -> callback.onResult(success));
        });
    }

    public void reset(String slot, ResultListener callback) {
        if (closed) return;
        DISK.execute(() -> {
            boolean success = deleteImage(slot);
            VERSION.incrementAndGet();
            deliver(() -> callback.onResult(success));
        });
    }

    public void resetAll(ResultListener callback) {
        if (closed) return;
        DISK.execute(() -> {
            boolean result = deleteImage(COMMON);
            for (WeatherKind kind : WeatherKind.values()) {
                result &= deleteImage(slot(kind, true));
                result &= deleteImage(slot(kind, false));
            }
            VERSION.incrementAndGet();
            boolean success = result;
            deliver(() -> callback.onResult(success));
        });
    }

    long version() {
        return VERSION.get();
    }

    public void close() {
        closed = true;
    }

    private void deliver(Runnable callback) {
        if (closed) return;
        main.post(() -> {
            if (!closed) callback.run();
        });
    }

    private boolean saveImage(String slot, Uri uri) {
        if (!directory.isDirectory() && !directory.mkdirs()) return false;
        File source = null;
        Bitmap decoded = null;
        Bitmap bitmap = null;
        try {
            source = File.createTempFile("import_", ".tmp", directory);
            try (InputStream input = resolver.openInputStream(uri);
                 FileOutputStream output = new FileOutputStream(source)) {
                if (input == null) return false;
                byte[] buffer = new byte[32 * 1024];
                long copied = 0;
                int read;
                while ((read = input.read(buffer)) != -1) {
                    copied += read;
                    if (copied > MAX_IMPORT_BYTES) return false;
                    output.write(buffer, 0, read);
                }
            }

            String path = source.getPath();
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, options);
            if (options.outWidth <= 0 || options.outHeight <= 0) return false;

            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            int edge = Math.max(options.outWidth, options.outHeight);
            while (edge / options.inSampleSize > MAX_EDGE) options.inSampleSize *= 2;
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            decoded = BitmapFactory.decodeFile(path, options);
            if (decoded == null) return false;
            bitmap = orient(decoded, path);
            write(file(slot), bitmap);
            CACHE.remove(file(slot).getAbsolutePath());
            VERSION.incrementAndGet();
            return true;
        } catch (IOException | RuntimeException | OutOfMemoryError failure) {
            return false;
        } finally {
            if (bitmap != null && bitmap != decoded) bitmap.recycle();
            if (decoded != null) decoded.recycle();
            if (source != null) source.delete();
        }
    }

    private static Bitmap orient(Bitmap bitmap, String path) {
        int orientation;
        try {
            orientation = new ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
        } catch (IOException | RuntimeException unsupported) {
            return bitmap;
        }
        Matrix matrix = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:
                matrix.setScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_180:
                matrix.setRotate(180);
                break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:
                matrix.setScale(1, -1);
                break;
            case ExifInterface.ORIENTATION_TRANSPOSE:
                matrix.setRotate(90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_90:
                matrix.setRotate(90);
                break;
            case ExifInterface.ORIENTATION_TRANSVERSE:
                matrix.setRotate(-90);
                matrix.postScale(-1, 1);
                break;
            case ExifInterface.ORIENTATION_ROTATE_270:
                matrix.setRotate(-90);
                break;
            default:
                return bitmap;
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
    }

    private static void write(File file, Bitmap bitmap) throws IOException {
        AtomicFile atomic = new AtomicFile(file);
        FileOutputStream output = atomic.startWrite();
        try {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                throw new IOException("Image encoding failed");
            }
            atomic.finishWrite(output);
        } catch (IOException | RuntimeException | OutOfMemoryError failure) {
            atomic.failWrite(output);
            throw failure;
        }
    }

    private Bitmap read(String slot) {
        File file = file(slot);
        String key = file.getAbsolutePath();
        Bitmap cached = CACHE.get(key);
        if (cached != null) return cached;
        try (InputStream input = new AtomicFile(file).openRead()) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap bitmap = BitmapFactory.decodeStream(input, null, options);
            if (bitmap != null) CACHE.put(key, bitmap);
            return bitmap;
        } catch (IOException | RuntimeException | OutOfMemoryError failure) {
            return null;
        }
    }

    private boolean deleteImage(String slot) {
        File file = file(slot);
        CACHE.remove(file.getAbsolutePath());
        new AtomicFile(file).delete();
        return !has(slot);
    }

    private File file(String slot) {
        if (!COMMON.equals(slot)) {
            boolean valid = false;
            for (WeatherKind kind : WeatherKind.values()) {
                if (slot(kind, true).equals(slot) || slot(kind, false).equals(slot)) {
                    valid = true;
                    break;
                }
            }
            if (!valid) throw new IllegalArgumentException("Unknown background slot");
        }
        return new File(directory, slot + ".jpg");
    }
}
