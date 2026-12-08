package jp.atserver186.clockweather;

import android.content.Context;
import androidx.appcompat.widget.AppCompatImageView;

/** A decorative Material icon tinted by its parent component. */
final class MaterialIcon extends AppCompatImageView {
    private int iconResource;

    MaterialIcon(Context context, int resource, int insetDp) {
        super(context);
        int inset = Math.round(insetDp * getResources().getDisplayMetrics().density);
        setPadding(inset, inset, inset, inset);
        setScaleType(ScaleType.FIT_CENTER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setIcon(resource);
    }

    void setIcon(int resource) {
        if (resource == iconResource) return;
        iconResource = resource;
        setImageResource(resource);
    }
}
