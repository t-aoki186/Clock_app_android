package jp.atserver186.clockweather;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.widget.TextView;

final class DashboardStyle {
    static final float SECONDS_RATIO = 0.34f;
    static final int SECONDS_COLOR = Color.WHITE;
    static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("sans-serif", Typeface.NORMAL);

    private DashboardStyle() { }

    static int dp(Context context, float value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    static TextView text(Context context, float size, Typeface typeface) {
        TextView view = new TextView(context);
        view.setTextSize(size);
        view.setTypeface(typeface);
        view.setIncludeFontPadding(false);
        return view;
    }

    static void updateText(TextView view, String value) {
        if (!value.contentEquals(view.getText())) view.setText(value);
    }

    static GradientDrawable shape(Context context, int color, int outline, float... corners) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        if (corners.length == 1) {
            drawable.setCornerRadius(dp(context, corners[0]));
        } else {
            float[] radii = new float[8];
            for (int i = 0; i < corners.length; i++) {
                radii[i * 2] = dp(context, corners[i]);
                radii[i * 2 + 1] = radii[i * 2];
            }
            drawable.setCornerRadii(radii);
        }
        drawable.setStroke(dp(context, 1), outline);
        return drawable;
    }

    static RippleDrawable button(Context context, int color, int ink, float corner) {
        int pressed = Color.argb(40, Color.red(ink), Color.green(ink), Color.blue(ink));
        return new RippleDrawable(ColorStateList.valueOf(pressed),
                shape(context, color, Color.TRANSPARENT, corner), null);
    }
}
