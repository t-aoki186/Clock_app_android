package jp.soradokei.clock;

import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.slider.Slider;

final class FontEditor {
    final FittedClockText preview;
    private final SettingsWidgets ui;
    private final SettingsStore settings;
    private final Runnable updateClock;
    private final Slider[] sliders = new Slider[ClockFont.values().length];
    private final TextView[] values = new TextView[sliders.length];
    private boolean date, binding, pending;

    FontEditor(SettingsWidgets ui, SettingsStore settings, Runnable updateClock, boolean date) {
        this.ui = ui;
        this.settings = settings;
        this.updateClock = updateClock;
        this.date = date;
        preview = new FittedClockText(ui.context, 0);
        preview.setGravity(Gravity.CENTER);
        preview.setTextColor(ui.onSoft);
        preview.setBackground(ui.shape(ui.soft, 18));
        ui.inset(preview, 8, 4, 8, 4);
        showPreview();
    }

    boolean editingDate() { return date; }

    void populate(LinearLayout list) {
        MaterialButtonToggleGroup group = new MaterialButtonToggleGroup(ui.context);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        MaterialButton time = segment(group, R.string.font_clock);
        MaterialButton calendar = segment(group, R.string.font_date);
        group.check(date ? calendar.getId() : time.getId());
        list.addView(group);
        if (!ClockFont.VARIABLE) {
            TextView hint = ui.text(ui.context.getString(R.string.font_static), 14, ui.muted, false);
            ui.inset(hint, 8, 10, 8, 6);
            list.addView(hint);
        }
        for (ClockFont axis : ClockFont.values()) {
            int i = axis.ordinal();
            LinearLayout control = ui.column();
            control.setBackground(ui.shape(ui.card, 16));
            ui.inset(control, 14, 8, 14, 0);
            LinearLayout header = ui.row();
            header.addView(ui.text(ui.context.getString(axis.label), 15, ui.ink, true),
                    new LinearLayout.LayoutParams(0, -2, 1));
            values[i] = ui.text("", 14, ui.primary, true);
            header.addView(values[i]);
            control.addView(header);
            Slider slider = sliders[i] = ui.slider(axis.label, axis.min, axis.max, axis.normal);
            slider.setEnabled(ClockFont.VARIABLE);
            slider.addOnChangeListener((widget, value, fromUser) -> {
                if (binding || !ClockFont.VARIABLE) return;
                int v = Math.round(value);
                values[i].setText(String.valueOf(v));
                settings.setFontValue(this.date, axis, v);
                if (!pending) {
                    pending = true;
                    preview.postOnAnimation(() -> {
                        pending = false;
                        showPreview();
                        updateClock.run();
                    });
                }
            });
            control.addView(slider, new LinearLayout.LayoutParams(-1, ui.dp(48)));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = ui.dp(3);
            list.addView(control, lp);
        }
        if (ClockFont.VARIABLE) {
            list.addView(ui.button(ui.context.getString(R.string.font_reset), false, () -> {
                settings.resetFont(this.date);
                bind();
                updateClock.run();
            }));
        }
        group.addOnButtonCheckedListener((parent, id, checked) -> {
            if (!checked) return;
            this.date = id == calendar.getId();
            bind();
        });
        bind();
    }

    private MaterialButton segment(MaterialButtonToggleGroup group, int label) {
        MaterialButton button = new MaterialButton(ui.context, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setId(View.generateViewId());
        button.setText(label);
        button.setSingleLine();
        group.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        return button;
    }

    private void bind() {
        binding = true;
        for (ClockFont axis : ClockFont.values()) {
            int v = ClockFont.VARIABLE ? settings.fontValue(date, axis) : axis.normal;
            sliders[axis.ordinal()].setValue(v);
            values[axis.ordinal()].setText(String.valueOf(v));
        }
        binding = false;
        showPreview();
    }

    private void showPreview() {
        DashboardStyle.updateText(preview, ui.context.getString(date ? R.string.font_preview_date : R.string.font_preview_time));
        preview.maximum(ui.dp(date ? 26 : 38));
        ClockFont.apply(preview, settings, date);
    }
}
