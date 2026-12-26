package jp.atserver186.clockweather;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.TypedValue;
import android.util.LruCache;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.TextView;

/** Draw in the provider process, where bundled fonts and variable axes are available on all supported hosts. */
final class WidgetText {
    private static final int MAX_WIDTH_PX = 600;
    private static final LruCache<String, Glyphs> SECONDS = new LruCache<String, Glyphs>(512 * 1024) {
        @Override protected int sizeOf(String key, Glyphs glyphs) { return glyphs.bitmap.getByteCount(); }
    };

    enum Role { CLOCK, TEMPERATURE, WEATHER }

    static final class Glyphs {
        final Bitmap bitmap;
        final int baseline;

        Glyphs(Bitmap bitmap, int baseline) {
            this.bitmap = bitmap;
            this.baseline = baseline;
        }

        int belowBaseline(int densityDpi) {
            return Math.round((bitmap.getHeight() - baseline) * (float) densityDpi / bitmap.getDensity());
        }
    }

    static Glyphs set(RemoteViews views, int id, Context context, String text, float sizeDp,
                      float maxWidthDp, int color, SettingsStore settings, Role role) {
        float scale = Math.min(2, context.getResources().getDisplayMetrics().density);
        // Reduce bitmap resolution on large clocks to preserve the time-to-seconds ratio.
        if (id == R.id.widget_bitmap_time && settings.showSeconds()) {
            scale = Math.min(scale, MAX_WIDTH_PX / (sizeDp * 3));
        }
        String key = id == R.id.widget_bitmap_seconds ? text + "/" + sizeDp + "/" + maxWidthDp + "/" + scale : null;
        Glyphs glyphs = key == null ? null : SECONDS.get(key);
        if (glyphs == null) {
            glyphs = render(context, text, sizeDp, maxWidthDp, color, settings, role, scale);
            if (key != null) SECONDS.put(key, glyphs);
        }
        views.setImageViewBitmap(id, glyphs.bitmap);
        views.setContentDescription(id, text);
        return glyphs;
    }

    private static Glyphs render(Context context, String text, float sizeDp, float maxWidthDp,
                                 int color, SettingsStore settings, Role role, float scale) {
        TextView label = new TextView(context);
        if (role == Role.TEMPERATURE) ClockFont.temperature(label, settings, true);
        else if (role == Role.CLOCK) ClockFont.black(label);
        else if (settings.widgetExtraBold()) ClockFont.widgetExtraBold(label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(1, sizeDp * scale));
        float available = Math.max(1, Math.min(MAX_WIDTH_PX, maxWidthDp * scale) - 4);
        float advance = label.getPaint().measureText(text);
        if (advance > available) label.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.getTextSize() * available / advance);
        label.setIncludeFontPadding(true);
        label.setSingleLine(true);
        label.setPadding(2, 0, 2, 0);
        label.setTextColor(color);
        label.setText(text);
        label.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = Math.max(1, label.getMeasuredWidth());
        int h = Math.max(1, label.getMeasuredHeight());
        label.layout(0, 0, w, h);
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        label.draw(new Canvas(bitmap));
        bitmap.setDensity(Math.round(160 * scale));
        return new Glyphs(bitmap, label.getBaseline());
    }

    private WidgetText() {}
}
