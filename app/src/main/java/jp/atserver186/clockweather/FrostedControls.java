package jp.atserver186.clockweather;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** Captures only while opening. The same filtered backdrop works on API 21 and later. */
final class FrostedControls extends FrameLayout {
    private final Paint filter = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect bounds = new Rect();
    private Bitmap backdrop;

    FrostedControls(Context context) {
        super(context);
        setWillNotDraw(false);
        setVisibility(GONE);
        setFocusable(true);
    }

    void show() {
        ViewGroup scene = (ViewGroup) getParent();
        if (getVisibility() == VISIBLE || scene == null || scene.getWidth() == 0 || scene.getHeight() == 0) return;
        int w = Math.max(1, scene.getWidth() / 12);
        int h = Math.max(1, scene.getHeight() / 12);
        backdrop = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(backdrop);
        canvas.scale((float) w / scene.getWidth(), (float) h / scene.getHeight());
        scene.draw(canvas);
        // Average neighbouring samples before magnifying, softening both text and custom photos.
        int[] pixels = new int[w * h];
        backdrop.getPixels(pixels, 0, w, 0, 0, w, h);
        int[] blurred = pixels.clone();
        for (int y = 1; y < h - 1; y++) {
            for (int x = 1; x < w - 1; x++) {
                int r = 0, g = 0, b = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int color = pixels[(y + dy) * w + x + dx];
                        r += Color.red(color);
                        g += Color.green(color);
                        b += Color.blue(color);
                    }
                }
                blurred[y * w + x] = Color.rgb(r / 9, g / 9, b / 9);
            }
        }
        backdrop.setPixels(blurred, 0, w, 0, 0, w, h);
        setVisibility(VISIBLE);
    }

    void hide() {
        setVisibility(GONE);
        backdrop = null;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (backdrop != null) {
            bounds.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(backdrop, null, bounds, filter);
        }
        canvas.drawColor(0x80505b6c);
    }
}
