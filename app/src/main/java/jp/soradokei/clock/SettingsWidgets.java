package jp.soradokei.clock;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

final class SettingsWidgets {
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Context context;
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
        this.context = context;
        surface = dark ? 0xff111827 : 0xfff2f5fe;
        card = dark ? 0xff202a3e : 0xffffffff;
        ink = dark ? 0xfff4f6ff : 0xff152340;
        muted = dark ? 0xffbecbe7 : 0xff495b7d;
        primary = dark ? 0xffbdcaff : 0xff3954ad;
        onPrimary = dark ? 0xff1c3276 : Color.WHITE;
        soft = dark ? 0xff303f62 : 0xffe4ebfc;
        line = dark ? 0xff3b4a6a : 0xffe5e9f5;
        ripple = dark ? 0x25c9d7ff : 0x20334584;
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
        Button button = new Button(context);
        button.setAllCaps(false);
        button.setTypeface(MEDIUM);
        button.setTextSize(14);
        button.setTextColor(filled ? onPrimary : primary);
        button.setText(label);
        button.setBackground(clickable(filled ? primary : soft, 24));
        button.setStateListAnimator(null);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setMinimumHeight(dp(48));
        inset(button, 16, 6, 16, 6);
        button.setOnClickListener(view -> action.run());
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
        row.setOnClickListener(view -> action.run());
        row.setFocusable(true);
        return row;
    }

    Switch switchView(CharSequence label, boolean checked) {
        Switch toggle = new Switch(context);
        toggle.setTextOn("");
        toggle.setTextOff("");
        toggle.setShowText(false);
        toggle.setChecked(checked);
        toggle.setContentDescription(label);
        Drawable thumb = toggle.getThumbDrawable();
        Drawable track = toggle.getTrackDrawable();
        if (thumb != null) thumb.mutate().setTintList(tints(onPrimary, muted));
        if (track != null) track.mutate().setTintList(tints(primary, line));
        return toggle;
    }

    private static ColorStateList tints(int checked, int unchecked) {
        return new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{checked, unchecked});
    }

    Dialog createDialog(CharSequence title, LinearLayout content) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout panel = column();
        inset(panel, 20, 16, 20, 16);
        TextView header = text(title, 23, ink, true);
        heading(header);
        inset(header, 0, 0, 0, 10);
        panel.addView(header);
        if (content.getParent() instanceof ViewGroup) ((ViewGroup) content.getParent()).removeView(content);
        panel.addView(content, new LinearLayout.LayoutParams(-1, -2));
        ScrollView viewport = scroll(panel);
        viewport.setBackground(shape(card, 28));
        viewport.setClipToOutline(true);
        viewport.setVerticalScrollBarEnabled(false);
        dialog.setContentView(viewport);
        return dialog;
    }

    void show(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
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
