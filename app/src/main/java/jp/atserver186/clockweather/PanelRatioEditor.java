package jp.atserver186.clockweather;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.slider.Slider;

/** Shared controls. The screen saver uses its existing live scene instead of a second preview. */
@android.annotation.SuppressLint("ViewConstructor") // Built in code with the target and its preview callback.
final class PanelRatioEditor extends LinearLayout {
    private final TextView clock;
    private final TextView weather;
    private boolean dragging;

    PanelRatioEditor(SettingsWidgets ui, PanelRatio target, View preview, Runnable change) {
        super(ui.context);
        setOrientation(VERTICAL);
        ui.inset(this, 14, 2, 14, 6);
        setBackground(ui.shape(ui.panel, 22));
        int title = target == PanelRatio.WIDGET ? R.string.panel_ratio_widget : R.string.panel_ratio_title;
        int initial = ui.settings.clockPercent(target);
        Slider slider = ui.slider(title, PanelRatio.MIN, PanelRatio.MAX, initial);
        slider.setStepSize(PanelRatio.STEP);
        slider.setId(R.id.panel_ratio_slider);
        slider.setSaveEnabled(false);
        slider.setLabelFormatter(value -> getContext().getString(R.string.panel_ratio_clock, Math.round(value)));

        LinearLayout header = ui.row();
        TextView heading = ui.text(getContext().getString(title), 15, ui.ink, true);
        ui.heading(heading);
        header.addView(heading, new LayoutParams(0, -2, 1));
        MaterialButton reset = new MaterialButton(ui.context, null,
                com.google.android.material.R.attr.materialIconButtonStyle);
        reset.setId(R.id.panel_ratio_reset);
        reset.setIconResource(R.drawable.ic_material_restore);
        reset.setIconTint(ColorStateList.valueOf(ui.primary));
        reset.setContentDescription(getContext().getString(R.string.panel_ratio_reset));
        reset.setOnClickListener(view -> {
            ui.feedback(view);
            slider.setValue(PanelRatio.DEFAULT);
        });
        header.addView(reset, ui.dp(48), ui.dp(48));
        addView(header);
        if (preview != null) addView(preview, new LayoutParams(-1, -2));

        LinearLayout labels = ui.row();
        ui.inset(labels, 2, preview == null ? 0 : 4, 2, 0);
        clock = ui.text("", 14, ui.primary, true);
        weather = ui.text("", 14, ui.ink, true);
        weather.setGravity(Gravity.END);
        showValues(initial);
        android.content.res.Configuration config = getResources().getConfiguration();
        if (preview != null && config.screenWidthDp >= 570 && config.fontScale <= 1.25f) {
            labels.addView(clock);
            labels.addView(slider, new LayoutParams(0, ui.dp(48), 1));
            labels.addView(weather);
            addView(labels);
        } else {
            labels.addView(clock, new LayoutParams(0, -2, 1));
            labels.addView(weather, new LayoutParams(0, -2, 1));
            addView(labels);
            addView(slider, new LayoutParams(-1, ui.dp(48)));
        }
        slider.addOnChangeListener((bar, value, fromUser) -> {
            int percent = Math.round(value);
            showValues(percent);
            ui.settings.setClockPercent(target, percent);
            change.run();
            if (target == PanelRatio.WIDGET && !dragging) ClockWidgets.refreshCombined(getContext());
        });
        if (target == PanelRatio.WIDGET) {
            // Avoid broadcasting bitmap updates to every launcher host on each drag step.
            slider.addOnSliderTouchListener(new Slider.OnSliderTouchListener() {
                @Override public void onStartTrackingTouch(Slider bar) { dragging = true; }
                @Override public void onStopTrackingTouch(Slider bar) {
                    dragging = false;
                    ClockWidgets.refreshCombined(getContext());
                }
            });
        }
    }

    private void showValues(int percent) {
        clock.setText(getContext().getString(R.string.panel_ratio_clock, percent));
        weather.setText(getContext().getString(R.string.panel_ratio_weather, 100 - percent));
    }
}
