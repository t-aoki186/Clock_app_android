package jp.atserver186.clockweather;

import android.graphics.Typeface;
import android.os.Build;
import android.widget.TextView;

/** Font axis limits and defaults from the bundled font's fvar table. */
enum ClockFont {
    WEIGHT("wght", 1, 400, 1000, R.string.font_weight),
    SLANT("slnt", -10, 0, 0, R.string.font_slant),
    WIDTH("wdth", 25, 100, 151, R.string.font_width);

    final String tag;
    final int min, normal, max, label;
    static final boolean VARIABLE = Build.VERSION.SDK_INT >= 26;
    private static Typeface face;
    private static Typeface nunitoBlack;

    ClockFont(String tag, int min, int normal, int max, int label) {
        this.tag = tag;
        this.min = min;
        this.normal = normal;
        this.max = max;
        this.label = label;
    }

    int clamp(int value) { return Math.max(min, Math.min(max, value)); }

    static void install(TextView view) {
        // Called only on the UI thread. Both types retain Android's fallback for Japanese glyphs.
        if (face == null) face = Typeface.createFromAsset(view.getContext().getAssets(),
                VARIABLE ? "fonts/google_sans_flex.ttf" : "fonts/google_sans_regular.ttf");
        view.setTypeface(face);
        view.setFontFeatureSettings("tnum");
    }

    static void apply(TextView view, SettingsStore store, boolean date) {
        if (store.useBoldFont()) {
            if (nunitoBlack == null) nunitoBlack = Typeface.createFromAsset(view.getContext().getAssets(),
                    "fonts/nunito_black.ttf");
            if (VARIABLE && view.getFontVariationSettings() != null) view.setFontVariationSettings(null);
            if (view.getTypeface() != nunitoBlack) view.setTypeface(nunitoBlack);
            return;
        }
        if (nunitoBlack != null && view.getTypeface() == nunitoBlack) install(view);
        if (!VARIABLE) return;
        String axes = "'wght' " + store.fontValue(date, WEIGHT) + ", 'slnt' "
                + store.fontValue(date, SLANT) + ", 'wdth' " + store.fontValue(date, WIDTH);
        if (!axes.equals(view.getFontVariationSettings())) view.setFontVariationSettings(axes);
    }
}
