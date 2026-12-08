package jp.atserver186.clockweather;

import android.content.Context;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.Gravity;
import androidx.appcompat.widget.AppCompatTextView;

/** Fits a single shaped line, including space for slanted glyphs and fallback fonts. */
final class FittedClockText extends AppCompatTextView {
    private final Paint probe = new Paint();
    private final int digits;
    private float maximumPx;

    FittedClockText(Context context, int digits) {
        super(context);
        this.digits = digits;
        setGravity(Gravity.CENTER);
        setSingleLine();
        setHorizontallyScrolling(false);
        setTextDirection(TEXT_DIRECTION_LTR);
        ClockFont.install(this);
    }

    void maximum(float px) {
        if (px != maximumPx) {
            maximumPx = px;
            requestLayout();
        }
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        probe.set(getPaint());
        probe.setTextSize(maximumPx);
        float advance = probe.measureText(getText().toString());
        if (digits > 0) {
            float widest = 0;
            for (char digit = '0'; digit <= '9'; digit++) {
                widest = Math.max(widest, probe.measureText(String.valueOf(digit)));
            }
            advance = Math.max(advance, widest * digits + (digits == 4 ? probe.measureText(":") : 0));
        }
        // Reserve ink overhang on both sides, also for the most slanted, wide instances.
        float ideal = advance + maximumPx * 0.32f + 2;
        int limit = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                ? (int) Math.ceil(ideal) : MeasureSpec.getSize(widthSpec);
        int padding = getPaddingLeft() + getPaddingRight();
        int width = Math.min(limit, (int) Math.ceil(ideal) + padding);
        float size = Math.max(1, maximumPx * Math.min(1f, (width - padding) / ideal));
        if (size != getTextSize()) setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
        super.onMeasure(MeasureSpec.makeMeasureSpec(
                MeasureSpec.getMode(widthSpec) == MeasureSpec.EXACTLY ? limit : width,
                MeasureSpec.EXACTLY), heightSpec);
    }
}
