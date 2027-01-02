package jp.atserver186.clockweather;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

/** Opened from Display settings or the settings button in Android's screen saver picker. */
public final class ScreenSaverSettingsActivity extends Activity {
    private SettingsWidgets ui;
    private SettingsStore settings;
    private FrameLayout root;
    private LinearLayout editor;
    private FrameLayout holder;
    private ScreenSaverView preview;
    private TextView direction;
    private boolean expanded;
    private boolean wide;
    private int sample;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = new SettingsStore(this);
        ui = new SettingsWidgets(this, settings.darkMode(this));
        if (state != null) sample = state.getInt("sample");
        root = new FrameLayout(this);
        root.setBackgroundColor(ui.surface);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(root);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        bars.setAppearanceLightStatusBars(!ui.dark);
        bars.setAppearanceLightNavigationBars(!ui.dark);
        if (!ui.dark && Build.VERSION.SDK_INT < 23) getWindow().setStatusBarColor(ui.primary);
        if (!ui.dark && Build.VERSION.SDK_INT < 26) getWindow().setNavigationBarColor(ui.primary);
        editor = ui.column();
        ViewCompat.setOnApplyWindowInsetsListener(editor, (view, insets) -> {
            Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            return insets;
        });
        root.addView(editor);
        Configuration config = getResources().getConfiguration();
        wide = config.screenWidthDp > config.screenHeightDp && config.screenWidthDp >= 570;
        LinearLayout toolbar = ui.row();
        ui.inset(toolbar, 6, 0, 10, 0);
        toolbar.addView(ui.backButton(R.string.saver_back, ui.ink, this::finish), ui.dp(48), ui.dp(48));
        TextView title = ui.text(getString(R.string.saver_title), 18, ui.ink, true);
        toolbar.addView(title);
        editor.addView(toolbar);

        LinearLayout contents = wide ? ui.row() : ui.column();
        ui.inset(contents, 14, 4, 14, 14);
        if (wide) {
            editor.addView(contents, new LinearLayout.LayoutParams(-1, 0, 1));
        } else {
            TextView header = ui.text(getString(R.string.saver_title), 20, ui.ink, true);
            ui.inset(header, 0, 24, 0, 24);
            ui.heading(header);
            contents.addView(header);
            ScrollView scroll = ui.scroll(contents);
            title.setVisibility(View.INVISIBLE);
            scroll.getViewTreeObserver().addOnScrollChangedListener(() ->
                    title.setVisibility(scroll.getScrollY() > header.getHeight() / 2 ? View.VISIBLE : View.INVISIBLE));
            editor.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        }

        LinearLayout card = previewCard();
        LinearLayout controls = ui.column();
        controls.addView(new PanelRatioEditor(ui, PanelRatio.SAVER, null, preview::applyRatio));
        controls.addView(styles(), separated());
        controls.addView(orientation(), separated());
        TextView hint = ui.text(getString(R.string.saver_enable_hint), 13, ui.muted, false);
        ui.inset(hint, 10, 12, 10, 4);
        controls.addView(hint);
        if (wide) {
            contents.addView(ui.scroll(card), new LinearLayout.LayoutParams(0, -1, 0.56f));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -1, 0.44f);
            right.setMarginStart(ui.dp(14));
            contents.addView(ui.scroll(controls), right);
        } else {
            contents.addView(card);
            contents.addView(controls, separated());
        }
        updateDirection();
        if (state != null && state.getBoolean("expanded")) toggleFullScreen();
    }

    private LinearLayout.LayoutParams separated() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = ui.dp(14);
        return params;
    }

    private LinearLayout card() {
        LinearLayout card = ui.column();
        ui.inset(card, 14, 10, 14, 12);
        card.setBackground(ui.shape(ui.panel, 24));
        return card;
    }

    private LinearLayout heading(int icon, int label) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(34));
        row.addView(ui.icon(icon, ui.primary, 0, 0), ui.dp(19), ui.dp(19));
        TextView title = ui.text(getString(label), 14, ui.ink, true);
        ui.inset(title, 8, 0, 4, 0);
        ui.heading(title);
        row.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        return row;
    }

    private LinearLayout previewCard() {
        LinearLayout card = card();
        LinearLayout header = heading(R.drawable.ic_material_auto_awesome, R.string.saver_live_preview);
        direction = ui.text("", 12, ui.onSecondary, true);
        direction.setBackground(ui.shape(ui.secondary, 20));
        ui.inset(direction, 9, 3, 9, 3);
        direction.setCompoundDrawablePadding(ui.dp(4));
        header.addView(direction);
        card.addView(header);
        holder = new FrameLayout(this);
        preview = new ScreenSaverView(this, settings, true);
        preview.setId(R.id.saver_preview);
        preview.setContentDescription(getString(R.string.saver_expand));
        preview.setOnClickListener(v -> { ui.feedback(v); toggleFullScreen(); });
        holder.addView(preview);
        card.addView(holder);
        HorizontalScrollView samples = new HorizontalScrollView(ui.context);
        samples.setHorizontalScrollBarEnabled(false);
        ChipGroup weather = group(true);
        weather.setChipSpacingHorizontal(ui.dp(6));
        addSample(weather, R.string.saver_current, null, true);
        for (WeatherKind kind : WeatherKind.values()) addSample(weather, kind.labelRes(), kind, true);
        addSample(weather, R.string.saver_night, WeatherKind.CLEAR, false);
        samples.addView(weather);
        ui.inset(samples, 0, 6, 0, 4);
        card.addView(samples);
        LinearLayout actions = ui.row();
        boolean stacked = getResources().getConfiguration().fontScale > 1.18f
                || getResources().getConfiguration().screenWidthDp < 340;
        if (stacked) actions.setOrientation(LinearLayout.VERTICAL);
        MaterialButton system = action(R.string.saver_enable, R.drawable.ic_material_open_in_new, true, this::openSystem);
        MaterialButton expand = action(R.string.saver_expand, R.drawable.ic_material_fullscreen, false, this::toggleFullScreen);
        LinearLayout.LayoutParams first = stacked ? new LinearLayout.LayoutParams(-1, -2)
                : new LinearLayout.LayoutParams(0, -2, 0.55f);
        if (!stacked) first.setMarginEnd(ui.dp(8));
        actions.addView(system, first);
        actions.addView(expand, stacked ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 0.45f));
        card.addView(actions);
        return card;
    }

    private MaterialButton action(int label, int icon, boolean filled, Runnable action) {
        MaterialButton button = (MaterialButton) ui.button(getString(label), filled, action);
        button.setTextSize(12);
        button.setIconResource(icon);
        button.setIconSize(ui.dp(16));
        button.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        button.setIconPadding(ui.dp(5));
        button.setIconTint(ColorStateList.valueOf(filled ? ui.onPrimary : ui.ink));
        button.setCornerRadius(ui.dp(14));
        ui.inset(button, 6, 4, 6, 4);
        if (!filled) {
            button.setStrokeWidth(ui.dp(1));
            button.setStrokeColor(ColorStateList.valueOf(ui.line));
            button.setBackgroundTintList(ColorStateList.valueOf(ui.panel));
            button.setTextColor(ui.ink);
        }
        return button;
    }

    private ChipGroup group(boolean singleLine) {
        ChipGroup group = new ChipGroup(ui.context);
        group.setSingleLine(singleLine);
        group.setSingleSelection(true);
        group.setSelectionRequired(true);
        return group;
    }

    private Chip choice(ChipGroup group, int id, int label, boolean checked, Runnable select) {
        Chip chip = new Chip(ui.context);
        chip.setId(id);
        chip.setText(label);
        chip.setTextSize(13);
        chip.setCheckable(true);
        android.graphics.drawable.Drawable check = androidx.appcompat.content.res.AppCompatResources
                .getDrawable(ui.context, R.drawable.ic_material_check).mutate();
        check.setTint(ui.onSecondary);
        chip.setCheckedIcon(check);
        chip.setCheckedIconVisible(true);
        chip.setSaveEnabled(false);
        chip.setOnClickListener(v -> { ui.feedback(v); select.run(); });
        group.addView(chip);
        if (checked) group.check(chip.getId());
        return chip;
    }

    private void addSample(ChipGroup group, int label, WeatherKind kind, boolean day) {
        boolean selected = sample == label || (sample == 0 && kind == null);
        Chip chip = choice(group, View.generateViewId(), label, selected, () -> {
            sample = label;
            preview.showPreviewWeather(kind, day);
        });
        chip.setCheckedIconVisible(false);
        if (selected && kind != null) preview.showPreviewWeather(kind, day);
    }

    private LinearLayout styles() {
        LinearLayout card = card();
        card.addView(heading(R.drawable.ic_material_dark_mode, R.string.saver_style));
        ChipGroup styles = group(false);
        styles.setChipSpacingHorizontal(ui.dp(12));
        styles.setChipSpacingVertical(ui.dp(2));
        choice(styles, R.id.saver_live_style, R.string.saver_live, !settings.saverBlack(), () -> selectStyle(false));
        choice(styles, R.id.saver_black_style, R.string.saver_black, settings.saverBlack(), () -> selectStyle(true));
        card.addView(styles);
        return card;
    }

    private void selectStyle(boolean black) {
        settings.setSaverBlack(black);
        preview.applyStyle();
    }

    private LinearLayout orientation() {
        LinearLayout card = card();
        card.addView(heading(R.drawable.ic_material_aspect_ratio, R.string.saver_direction));
        MaterialButtonToggleGroup options = (MaterialButtonToggleGroup) LayoutInflater.from(ui.context)
                .inflate(R.layout.saver_orientation, card, false);
        options.check(settings.saverPortrait() ? R.id.saver_portrait : R.id.saver_landscape);
        options.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            ui.feedback(group);
            settings.setSaverPortrait(id == R.id.saver_portrait);
            updateDirection();
            preview.applyStyle();
        });
        card.addView(options);
        return card;
    }

    private void updateDirection() {
        boolean portrait = settings.saverPortrait();
        direction.setText(portrait ? R.string.saver_portrait : R.string.saver_landscape);
        android.graphics.drawable.Drawable glyph = androidx.appcompat.content.res.AppCompatResources.getDrawable(this,
                portrait ? R.drawable.ic_material_stay_current_portrait
                : R.drawable.ic_material_stay_current_landscape).mutate();
        glyph.setTint(ui.onSecondary);
        glyph.setBounds(0, 0, ui.dp(15), ui.dp(15));
        direction.setCompoundDrawablesRelative(glyph, null, null, null);
        Configuration config = getResources().getConfiguration();
        int height = wide ? Math.max(106, config.screenHeightDp - 242)
                : portrait ? 290 : Math.min(310, Math.round(config.screenWidthDp * .49f));
        holder.setLayoutParams(new LinearLayout.LayoutParams(-1, ui.dp(height)));
    }

    private void openSystem() {
        try {
            // The picker launches its Customize intent in a new task. Keep it out of our own
            // back stack so Customize can bring this editor back to the foreground.
            startActivity(new Intent(Settings.ACTION_DREAM_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (ActivityNotFoundException | SecurityException unavailable) {
            Toast.makeText(this, R.string.saver_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void toggleFullScreen() {
        expanded = !expanded;
        ((ViewGroup) preview.getParent()).removeView(preview);
        editor.setVisibility(expanded ? View.GONE : View.VISIBLE);
        preview.setExpanded(expanded);
        preview.setContentDescription(getString(expanded ? R.string.saver_collapse : R.string.saver_expand));
        (expanded ? root : holder).addView(preview);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(getWindow(), root);
        if (expanded) {
            bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            bars.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars());
            ViewCompat.requestApplyInsets(editor);
        }
    }

    @Override public void onBackPressed() {
        if (expanded) toggleFullScreen();
        else super.onBackPressed();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("sample", sample);
        state.putBoolean("expanded", expanded);
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        preview.start();
    }

    @Override protected void onStop() {
        preview.stop();
        super.onStop();
    }

    @Override protected void onDestroy() {
        preview.release();
        super.onDestroy();
    }
}
