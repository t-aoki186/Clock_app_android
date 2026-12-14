package jp.atserver186.clockweather;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class SettingsPanes extends LinearLayout {
    interface Navigation { void select(SettingsCategory category); }

    private final SettingsWidgets ui;
    private final LinearLayout rail, panel, toolbar;
    private final TextView title;
    private final LinearLayout[] items = new LinearLayout[SettingsCategory.values().length];
    private final LinearLayout[] labels = new LinearLayout[items.length];
    private final MaterialIcon[] icons = new MaterialIcon[items.length];
    private final TextView[] names = new TextView[items.length];
    private final TextView[] descriptions = new TextView[items.length];
    private boolean compact;
    private View preview;
    private LinearLayout body;

    SettingsPanes(SettingsWidgets ui, Runnable back, Navigation navigation) {
        super(ui.context);
        this.ui = ui;
        ui.inset(this, 12, 8, 12, 10);
        setBackgroundColor(ui.surface);
        rail = ui.column();
        toolbar = ui.row();
        toolbar.addView(ui.backButton(R.string.settings_back, ui.ink, back), new LayoutParams(ui.dp(48), ui.dp(48)));
        title = ui.text(getResources().getString(R.string.settings_title), 24, ui.ink, true);
        ui.heading(title);
        toolbar.addView(title);
        rail.addView(toolbar, new LayoutParams(-1, ui.dp(56)));
        LinearLayout menu = ui.column();
        ui.inset(menu, 0, 8, 0, 0);
        for (SettingsCategory category : SettingsCategory.values()) {
            int i = category.ordinal();
            LinearLayout item = items[i] = ui.row();
            item.setMinimumHeight(ui.dp(60));
            ui.inset(item, 12, 8, 8, 8);
            MaterialIcon icon = icons[i] = ui.icon(category.icon, ui.muted, ui.card, 8);
            item.addView(icon, new LayoutParams(ui.dp(36), ui.dp(36)));
            LinearLayout label = labels[i] = ui.column();
            TextView name = names[i] = ui.text(getResources().getString(category.title), 15, ui.ink, true);
            TextView detail = descriptions[i] = ui.text(getResources().getString(category.summary), 12, ui.muted, false);
            label.addView(name);
            label.addView(detail);
            ui.inset(label, 10, 0, 0, 0);
            item.addView(label, new LayoutParams(0, -2, 1));
            item.setContentDescription(name.getText() + "、" + detail.getText());
            item.setFocusable(true);
            item.setOnClickListener(v -> { ui.feedback(v); navigation.select(category); });
            LayoutParams lp = new LayoutParams(-1, -2);
            lp.bottomMargin = ui.dp(4);
            menu.addView(item, lp);
        }
        rail.addView(ui.scroll(menu), new LayoutParams(-1, 0, 1));
        addView(rail, new LayoutParams(0, -1, 0.31f));
        panel = ui.column();
        panel.setBackground(ui.shape(ui.panel, 28));
        panel.setClipToOutline(true);
        LayoutParams panelParams = new LayoutParams(0, -1, 0.69f);
        panelParams.setMarginStart(ui.dp(12));
        addView(panel, panelParams);
    }

    @Override protected void onMeasure(int width, int height) {
        if (preview != null) {
            boolean pin = MeasureSpec.getSize(height) >= ui.dp(225);
            LinearLayout destination = pin ? panel : body;
            if (preview.getParent() != destination) {
                ((LinearLayout) preview.getParent()).removeView(preview);
                destination.addView(preview, pin ? 2 : 0, new LayoutParams(-1, -2));
            }
        }
        boolean narrow = MeasureSpec.getSize(width) < ui.dp(510);
        if (narrow != compact) {
            compact = narrow;
            LayoutParams lp = (LayoutParams) rail.getLayoutParams();
            lp.width = narrow ? ui.dp(54) : 0;
            lp.weight = narrow ? 0 : 0.31f;
            toolbar.setGravity(narrow ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            title.setVisibility(narrow ? GONE : VISIBLE);
            for (int i = 0; i < items.length; i++) {
                labels[i].setVisibility(narrow ? GONE : VISIBLE);
                items[i].setGravity(narrow ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
                ui.inset(items[i], narrow ? 0 : 12, 8, narrow ? 0 : 8, 8);
            }
        }
        super.onMeasure(width, height);
    }

    void select(SettingsCategory category) {
        for (int i = 0; i < items.length; i++) {
            boolean selected = i == category.ordinal();
            items[i].setSelected(selected);
            items[i].setBackground(ui.clickable(selected ? ui.soft : 0, 22));
            icons[i].setColorFilter(selected ? ui.onPrimary : ui.muted);
            icons[i].setBackground(ui.shape(selected ? ui.primary : ui.card, 24));
            names[i].setTextColor(selected ? ui.onSoft : ui.ink);
            descriptions[i].setTextColor(selected ? ui.onSoft : ui.muted);
        }
    }

    ScrollView show(int icon, int name, Runnable up, View pinned, LinearLayout list, boolean animate) {
        panel.removeAllViews();
        preview = pinned;
        body = list;
        LinearLayout header = ui.row();
        ui.inset(header, 16, 4, 16, 4);
        if (up == null) {
            header.addView(ui.icon(icon, ui.primary, 0, 4), new LayoutParams(ui.dp(32), ui.dp(32)));
        } else {
            header.addView(ui.backButton(R.string.nav_appearance, ui.primary, up),
                    new LayoutParams(ui.dp(48), ui.dp(48)));
        }
        TextView heading = ui.text(getResources().getString(name), 21, ui.ink, true);
        ui.inset(heading, 10, 0, 0, 0);
        ui.heading(heading);
        header.addView(heading, new LayoutParams(0, -2, 1));
        header.setMinimumHeight(ui.dp(56));
        panel.addView(header);
        View divider = new View(ui.context);
        divider.setBackgroundColor(ui.line);
        panel.addView(divider, new LayoutParams(-1, ui.dp(1)));
        if (pinned != null) panel.addView(pinned, new LayoutParams(-1, -2));
        ui.inset(list, 14, 12, 14, 14);
        ScrollView scroll = ui.scroll(list);
        scroll.setVerticalScrollBarEnabled(false);
        panel.addView(scroll, new LayoutParams(-1, 0, 1));
        if (animate && ui.settings.motionEnabled()) {
            scroll.setAlpha(0f);
            scroll.setTranslationX(ui.dp(8));
            scroll.animate().alpha(1f).translationX(0).setDuration(180).start();
        }
        return scroll;
    }
}
