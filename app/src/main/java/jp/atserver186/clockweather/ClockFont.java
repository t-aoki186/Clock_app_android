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
    private static Typeface extraBold;

    static void widgetExtraBold(TextView view) {
        if (extraBold == null) extraBold = androidx.core.content.res.ResourcesCompat.getFont(
                view.getContext(), R.font.nunito_extrabold);
        if (VARIABLE && view.getFontVariationSettings() != null) view.setFontVariationSettings(null);
        view.setTypeface(extraBold);
    }

    static void temperature(TextView view, SettingsStore settings, boolean widget) {
        String key = widget && settings.widgetExtraBold() ? "800" : settings.useBoldFont() ? "900" : axes(settings, false);
        if (key.equals(view.getTag(R.id.temperature_font))) return;
        if (widget && settings.widgetExtraBold()) widgetExtraBold(view);
        else {
            install(view);
            apply(view, settings, false);
        }
        view.setTag(R.id.temperature_font, key);
    }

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
        if (face == null) face = androidx.core.content.res.ResourcesCompat.getFont(view.getContext(),
                VARIABLE ? R.font.google_sans_flex : R.font.google_sans_regular);
        view.setTypeface(face);
        view.setFontFeatureSettings("tnum");
    }

    static void black(TextView view) {
        if (nunitoBlack == null) nunitoBlack = androidx.core.content.res.ResourcesCompat.getFont(
                view.getContext(), R.font.nunito_black);
        if (VARIABLE && view.getFontVariationSettings() != null) view.setFontVariationSettings(null);
        if (view.getTypeface() != nunitoBlack) view.setTypeface(nunitoBlack);
    }

    static void apply(TextView view, SettingsStore store, boolean date) {
        if (store.useBoldFont()) {
            black(view);
            return;
        }
        if (nunitoBlack != null && view.getTypeface() == nunitoBlack) install(view);
        if (!VARIABLE) return;
        String axes = axes(store, date);
        if (!axes.equals(view.getFontVariationSettings())) view.setFontVariationSettings(axes);
    }

    static String axes(SettingsStore store, boolean date) {
        return "'wght' " + store.fontValue(date, WEIGHT) + ", 'slnt' "
                + store.fontValue(date, SLANT) + ", 'wdth' " + store.fontValue(date, WIDTH);
    }
}
