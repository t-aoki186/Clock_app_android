package jp.atserver186.clockweather;

import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Generate independent reference glyphs on the device for comparison with launcher captures. */
final class WidgetGlyphSamples {
    static void write(Context context, String sample) {
        if (!sample.matches("[0-9]{1,2}:[0-9]{2}")) throw new IllegalArgumentException("Expected H:mm");
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        SettingsStore settings = new SettingsStore(context);
        for (Class<?> provider : new Class<?>[]{ClockWidgets.Clock.class, ClockWidgets.Combined.class}) {
            for (int id : manager.getAppWidgetIds(new ComponentName(context, provider))) {
                Bundle options = manager.getAppWidgetOptions(id);
                float width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
                if (provider == ClockWidgets.Combined.class) width *= .55f;
                int height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
                float scale = Math.min(2f, context.getResources().getDisplayMetrics().density);
                float size = ClockWidgets.clockSize(settings, width, height);
                if (settings.showSeconds()) scale = Math.min(scale, 600f / (size * 3));
                float timeWidth = width * (settings.showSeconds() ? .82f : settings.use24Hour() ? .98f : .75f);
                for (int font : new int[]{R.font.nunito_black, R.font.nunito_extrabold}) {
                    TextView label = new TextView(context);
                    label.setTypeface(ResourcesCompat.getFont(context, font));
                    label.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * scale);
                    float limit = Math.min(600, timeWidth * scale) - 4;
                    float advance = label.getPaint().measureText(sample);
                    if (advance > limit) label.setTextSize(TypedValue.COMPLEX_UNIT_PX, label.getTextSize() * limit / advance);
                    label.setSingleLine();
                    label.setPadding(2, 0, 2, 0);
                    label.setTextColor(0xffffffff);
                    label.setText(sample);
                    label.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                    int w = label.getMeasuredWidth(), h = label.getMeasuredHeight();
                    label.layout(0, 0, w, h);
                    Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                    label.draw(new Canvas(bitmap));
                    String filename = provider.getSimpleName() + "-" + context.getResources().getResourceEntryName(font) + ".png";
                    try (FileOutputStream out = new FileOutputStream(new File(context.getExternalFilesDir(null), filename))) {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                    } catch (IOException error) { throw new IllegalStateException(error); }
                }
            }
        }
    }
}
