package jp.atserver186.clockweather;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.ContextThemeWrapper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.slider.LabelFormatter;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import android.widget.TextView;

final class SettingsWidgets {
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    final Context context;
    final SettingsStore settings;
    void feedback(View view) {
        if (settings.hapticsEnabled()) view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
    }
    final boolean dark;
    final int panel;
    final int onSoft;
    final int secondary;
    final int onSecondary;
    final int surface;
    final int card;
    final int ink;
    final int muted;
    final int primary;
    final int onPrimary;
    final int soft;
    final int line;
    final int ripple;

    SettingsWidgets(Context context, boolean dark) {
        settings = new SettingsStore(context);
        this.dark = dark;
        this.context = new ContextThemeWrapper(context, dark ? R.style.SettingsDark : R.style.SettingsLight);
        surface = color(com.google.android.material.R.attr.colorSurface);
        panel = color(com.google.android.material.R.attr.colorSurfaceContainer);
        card = color(com.google.android.material.R.attr.colorSurfaceContainerHigh);
        ink = color(com.google.android.material.R.attr.colorOnSurface);
        muted = color(com.google.android.material.R.attr.colorOnSurfaceVariant);
        primary = color(androidx.appcompat.R.attr.colorPrimary);
        onPrimary = color(com.google.android.material.R.attr.colorOnPrimary);
        soft = color(com.google.android.material.R.attr.colorPrimaryContainer);
        onSoft = color(com.google.android.material.R.attr.colorOnPrimaryContainer);
        secondary = color(com.google.android.material.R.attr.colorSecondaryContainer);
        onSecondary = color(com.google.android.material.R.attr.colorOnSecondaryContainer);
        line = color(com.google.android.material.R.attr.colorOutlineVariant);
        ripple = androidx.core.graphics.ColorUtils.setAlphaComponent(primary, 36);
    }

    private int color(int attribute) {
        return MaterialColors.getColor(context, attribute, "Settings");
    }

    MaterialIcon icon(int resource, int color, int fill, int inset) {
        MaterialIcon icon = new MaterialIcon(context, resource, inset);
        icon.setColorFilter(color);
        icon.setBackground(shape(fill, 50));
        return icon;
    }

    Slider slider(int label, int min, int max, int value) {
        Slider slider = new Slider(context);
        slider.setHapticFeedbackEnabled(settings.hapticsEnabled());
        slider.setValueFrom(min);
        slider.setValueTo(max);
        slider.setStepSize(1);
        slider.setValue(value);
        slider.setTickVisible(false);
        slider.setLabelBehavior(LabelFormatter.LABEL_GONE);
        slider.setContentDescription(context.getString(label));
        return slider;
    }

    MaterialButton backButton(int label, int tint, Runnable action) {
        MaterialButton back = new MaterialButton(context, null,
                com.google.android.material.R.attr.materialIconButtonStyle);
        back.setIconResource(R.drawable.ic_material_arrow_back);
        back.setIconTint(ColorStateList.valueOf(tint));
        back.setContentDescription(context.getString(label));
        back.setOnClickListener(v -> { feedback(v); action.run(); });
        return back;
    }

    int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    GradientDrawable shape(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    Drawable clickable(int color, int radius) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), shape(color, radius), shape(Color.WHITE, radius));
    }

    TextView text(CharSequence value, int sp, int color, boolean medium) {
        TextView text = new TextView(context);
        text.setText(value);
        text.setTextSize(sp);
        text.setTextColor(color);
        if (medium) text.setTypeface(MEDIUM);
        return text;
    }

    void heading(View view) {
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    LinearLayout row() {
        LinearLayout layout = new LinearLayout(context);
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    void inset(View view, int start, int top, int end, int bottom) {
        view.setPaddingRelative(dp(start), dp(top), dp(end), dp(bottom));
    }

    void divider(LinearLayout layout) {
        View rule = new View(context);
        rule.setBackgroundColor(line);
        rule.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, dp(1));
        params.setMarginStart(dp(18));
        params.setMarginEnd(dp(18));
        layout.addView(rule, params);
    }

    Button button(CharSequence label, boolean filled, Runnable action) {
        MaterialButton button = new MaterialButton(context);
        button.setAllCaps(false);
        button.setTypeface(MEDIUM);
        button.setTextSize(14);
        button.setTextColor(filled ? onPrimary : primary);
        button.setText(label);
        button.setBackgroundTintList(ColorStateList.valueOf(filled ? primary : soft));
        button.setCornerRadius(dp(24));
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(dp(48));
        inset(button, 16, 6, 16, 6);
        button.setOnClickListener(view -> { feedback(view); action.run(); });
        return button;
    }

    LinearLayout settingRow(CharSequence title, CharSequence summary) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(56));
        inset(row, 18, 12, 18, 12);
        LinearLayout labels = column();
        labels.addView(text(title, 16, ink, true));
        if (summary != null && summary.length() > 0) {
            TextView details = text(summary, 13, muted, false);
            details.setPadding(0, dp(2), 0, 0);
            labels.addView(details);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    LinearLayout actionRow(CharSequence title, CharSequence summary, Runnable action) {
        LinearLayout row = settingRow(title, summary);
        MaterialIcon chevron = new MaterialIcon(context, R.drawable.ic_material_chevron_right, 0);
        chevron.setColorFilter(primary);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(24), dp(24));
        iconParams.setMarginStart(dp(8));
        row.addView(chevron, iconParams);
        row.setBackground(clickable(Color.TRANSPARENT, 16));
        row.setOnClickListener(view -> { feedback(view); action.run(); });
        row.setFocusable(true);
        return row;
    }

    MaterialSwitch switchView(CharSequence label, boolean checked) {
        MaterialSwitch toggle = new MaterialSwitch(context) {
            @Override public void setChecked(boolean value) {
                super.setChecked(value);
                if (!settings.motionEnabled()) jumpDrawablesToCurrentState();
            }
        };
        toggle.setChecked(checked);
        toggle.setContentDescription(label);
        return toggle;
    }

    Dialog createDialog(CharSequence title, LinearLayout content) {
        inset(content, 24, 12, 24, 16);
        return new MaterialAlertDialogBuilder(context).setTitle(title).setView(scroll(content)).create();
    }

    void show(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        if (!settings.motionEnabled()) window.setWindowAnimations(0);
        dialog.show();
        resize(dialog);
    }

    void resize(Dialog dialog) {
        Window window = dialog.getWindow();
        int width = Math.min(520, context.getResources().getConfiguration().screenWidthDp - 26);
        if (window != null) window.setLayout(dp(Math.max(200, width)), -2);
    }

    ScrollView scroll(LinearLayout list) {
        ScrollView scroll = new ScrollView(context);
        scroll.setNestedScrollingEnabled(true);
        scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        return scroll;
    }

    int listHeight() {
        int height = context.getResources().getConfiguration().screenHeightDp;
        return dp(Math.max(90, Math.min(352, (height - 175) / 2)));
    }
}
