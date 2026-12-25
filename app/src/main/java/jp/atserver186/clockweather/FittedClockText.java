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
    private boolean withSeconds;
    private boolean slanted;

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

    void clockSpacing(boolean withSeconds, boolean slanted) {
        if (this.withSeconds != withSeconds || this.slanted != slanted) {
            this.withSeconds = withSeconds;
            this.slanted = slanted;
            requestLayout();
        }
    }

    float idealWidth(float sizePx) {
        return idealWidth(sizePx, digits);
    }

    private float idealWidth(float sizePx, int visibleDigits) {
        probe.set(getPaint());
        probe.setTextSize(sizePx);
        float advance = probe.measureText(getText().toString());
        if (digits > 0) {
            float widest = 0;
            for (char digit = '0'; digit <= '9'; digit++) {
                widest = Math.max(widest, probe.measureText(String.valueOf(digit)));
            }
            advance = Math.max(advance, widest * visibleDigits + (digits == 4 ? probe.measureText(":") : 0));
        }
        // Upright clock digits need less overhang than slanted text and fallback glyphs.
        return advance + sizePx * (withSeconds && !slanted ? 0.06f : 0.32f) + 2;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // Size the font for HH:mm, but center h:mm and its seconds as one group.
        int visibleDigits = withSeconds && digits == 4 && length() == 4 ? 3 : digits;
        float ideal = idealWidth(maximumPx, visibleDigits);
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
