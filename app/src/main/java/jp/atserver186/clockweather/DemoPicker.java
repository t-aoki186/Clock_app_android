package jp.atserver186.clockweather;

import android.app.Dialog;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.widget.Button;
import android.widget.LinearLayout;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.util.EnumMap;

/** Holds a draft scene until the dialog's positive action is pressed. */
final class DemoPicker {
    interface Listener {
        void apply(WeatherKind kind, boolean day);
    }

    final Dialog dialog;
    private final MaterialButtonToggleGroup period;
    private final EnumMap<WeatherKind, Button> options = new EnumMap<>(WeatherKind.class);
    private final SettingsWidgets ui;
    WeatherKind selected;

    DemoPicker(SettingsWidgets ui, WeatherKind initial, boolean day, boolean demoActive, Listener listener) {
        this.ui = ui;
        LinearLayout content = ui.column();
        ui.inset(content, 20, 0, 20, 0);
        period = (MaterialButtonToggleGroup) LayoutInflater.from(ui.context)
                .inflate(R.layout.demo_period_group, content, false);
        period.check(day ? R.id.demo_day_button : R.id.demo_night_button);
        period.addOnButtonCheckedListener((group, id, checked) -> {
            if (checked) ui.feedback(group);
        });
        content.addView(period);

        LinearLayout grid = ui.column();
        LinearLayout row = null;
        int columns = ui.context.getResources().getConfiguration().screenWidthDp >= 420 ? 3 : 2;
        for (WeatherKind kind : WeatherKind.values()) {
            if (options.size() % columns == 0) {
                row = ui.row();
                row.setWeightSum(columns);
                grid.addView(row);
            }
            Button button = ui.button(ui.context.getString(kind.labelRes()), false, () -> select(kind));
            options.put(kind, button);
            int margin = ui.dp(4);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
            cell.setMargins(margin, margin, margin, margin);
            row.addView(button, cell);
        }
        select(initial);
        content.addView(ui.scroll(grid), new LinearLayout.LayoutParams(-1, -2, 1));
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(ui.context, R.style.ActionDialogTheme)
                .setTitle(R.string.demo_title).setView(content)
                .setPositiveButton(R.string.demo_apply, (d, which) -> listener.apply(selected, isDay()));
        if (demoActive) {
            builder.setNeutralButton(R.string.demo_live, (d, which) -> listener.apply(null, false));
        }
        dialog = builder.create();
    }

    boolean isDay() {
        return period.getCheckedButtonId() == R.id.demo_day_button;
    }

    private void select(WeatherKind kind) {
        boolean changed = selected != null && selected != kind;
        selected = kind;
        for (WeatherKind option : options.keySet()) {
            Button button = options.get(option);
            boolean active = option == selected;
            if (active && changed && ui.settings.motionEnabled()) {
                button.setScaleX(.94f);
                button.setScaleY(.94f);
                button.animate().scaleX(1f).scaleY(1f).setDuration(150).start();
            }
            button.setSelected(active);
            button.setTextColor(active ? ui.onPrimary : ui.onSoft);
            button.setBackgroundTintList(ColorStateList.valueOf(active ? ui.primary : ui.soft));
        }
    }
}
