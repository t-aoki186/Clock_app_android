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
    private static final LruCache<String, Bitmap> SECONDS = new LruCache<String, Bitmap>(512 * 1024) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getByteCount(); }
    };

    enum Role { CLOCK, TEMPERATURE, WEATHER }

    static void set(RemoteViews views, int id, Context context, String text, float sizeDp,
                    float maxWidthDp, int color, SettingsStore settings, Role role) {
        float scale = Math.min(2, context.getResources().getDisplayMetrics().density);
        String key = id == R.id.widget_bitmap_seconds ? text + "/" + sizeDp + "/" + maxWidthDp + "/" + scale : null;
        Bitmap bitmap = key == null ? null : SECONDS.get(key);
        if (bitmap == null) {
            bitmap = render(context, text, sizeDp, maxWidthDp, color, settings, role, scale);
            if (key != null) SECONDS.put(key, bitmap);
        }
        views.setImageViewBitmap(id, bitmap);
        views.setContentDescription(id, text);
    }

    private static Bitmap render(Context context, String text, float sizeDp, float maxWidthDp,
                                 int color, SettingsStore settings, Role role, float scale) {
        TextView label = new TextView(context);
        if (role == Role.TEMPERATURE) ClockFont.temperature(label, settings, true);
        else if (role == Role.CLOCK) ClockFont.black(label);
        else if (settings.widgetExtraBold()) ClockFont.widgetExtraBold(label);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(1, sizeDp * scale));
        float available = Math.max(1, Math.min(600, maxWidthDp * scale) - 4);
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
        return bitmap;
    }

    private WidgetText() {}
}
