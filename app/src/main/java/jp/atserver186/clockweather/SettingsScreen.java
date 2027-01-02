package jp.atserver186.clockweather;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import com.google.android.material.slider.Slider;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.radiobutton.MaterialRadioButton;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import android.widget.TextView;

import java.util.Locale;
import java.util.TimeZone;

public final class SettingsScreen {
    private static final int LOCATION_REQUEST = 7201;
    private static final String REPOSITORY_FILES = GitHubReleases.PROJECT + "/blob/main/";

    private final Activity activity;
    private final SettingsStore settings;
    private final WeatherRepository weather;
    private final Runnable close;
    private final Runnable onChange;
    private final LocationRegionHelper location;
    private final SettingsImages settingsImages;
    private final FrameLayout root;
    private SettingsWidgets ui;
    private ScrollView scroll;
    private SettingsPanes panes;
    private SettingsCategory category = SettingsCategory.CLOCK;
    private FontEditor fontEditor;
    private boolean showFont;
    private final Runnable updateClockFont;
    private Dialog dialog;
    private Dialog locationDialog;
    private boolean disposed;

    interface IndexChoice { void choose(int index); }

    public SettingsScreen(Activity activity, SettingsStore settings, BackgroundImages images,
                          WeatherRepository weather, Runnable close, Runnable onChange, Runnable updateClockFont) {
        this.activity = activity;
        this.settings = settings;
        this.weather = weather;
        this.close = close;
        this.updateClockFont = updateClockFont;
        this.onChange = onChange;
        location = new LocationRegionHelper(activity);
        settingsImages = new SettingsImages(this, images);
        root = new FrameLayout(activity);
        rebuild();
    }

    public View view() { return root; }
    public String pendingImageSlot() { return settingsImages.pendingSlot(); }
    public void restorePendingImageSlot(String slot) { settingsImages.restorePendingSlot(slot); }

    public boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        return settingsImages.onActivityResult(requestCode, resultCode, data);
    }

    public boolean onRequestPermissionsResult(int requestCode, String[] permissions, int[] grants) {
        if (requestCode != LOCATION_REQUEST) return false;
        if (disposed) return true;
        if (location.hasPermission()) locate();
        else toast(R.string.settings_location_denied);
        return true;
    }

    public void onConfigurationChanged() {
        if (dialog != null && dialog.isShowing()) ui.resize(dialog);
    }

    public void onStop() {
        if (locationDialog != null && dialog == locationDialog) dismissDialog();
        location.cancel();
    }

    public void dispose() {
        disposed = true;
        dismissDialog();
        location.cancel();
    }

    int surfaceColor() { return ui.surface; }

    void save(android.os.Bundle state) {
        state.putString("category", category.name());
        state.putBoolean("font_editor", showFont);
        state.putBoolean("font_date", fontEditor != null && fontEditor.editingDate());
        state.putInt("category_scroll", scroll.getScrollY());
    }

    void restore(android.os.Bundle state) {
        String saved = state.getString("category");
        for (SettingsCategory entry : SettingsCategory.values()) {
            if (entry.name().equals(saved)) category = entry;
        }
        showFont = category == SettingsCategory.APPEARANCE && state.getBoolean("font_editor");
        render(false, state.getBoolean("font_date"), state.getInt("category_scroll"));
    }

    boolean navigateUp() {
        if (!showFont) return false;
        select(SettingsCategory.APPEARANCE);
        return true;
    }

    private void select(SettingsCategory next) {
        if (category == next && !showFont) return;
        category = next;
        showFont = false;
        render(true, false, 0);
    }

    private void rebuild() {
        if (disposed) return;
        boolean dark = settings.darkMode(activity);
        if (ui == null || ui.dark != dark) {
            ui = new SettingsWidgets(activity, dark);
            panes = new SettingsPanes(ui, close, this::select);
            root.removeAllViews();
            root.addView(panes);
        }
        render(false, fontEditor != null && fontEditor.editingDate(), scroll == null ? 0 : scroll.getScrollY());
    }

    private void render(boolean animate, boolean date, int offset) {
        LinearLayout list = ui.column();
        panes.select(category);
        View pinned = null;
        fontEditor = null;
        if (showFont) {
            fontEditor = new FontEditor(ui, settings, updateClockFont, date);
            fontEditor.populate(list);
            LinearLayout preview = ui.column();
            ui.inset(preview, 14, 6, 14, 0);
            preview.addView(fontEditor.preview);
            pinned = preview;
        } else {
            switch (category) {
                case CLOCK: addClock(list); break;
                case WEATHER: addWeather(list); break;
                case APPEARANCE: addAppearance(list); addBackground(list); break;
                case DISPLAY: addDisplay(list); break;
                case WIDGET:
                    PanelRatioPreview widgetPreview = addRatio(list, PanelRatio.WIDGET);
                    LinearLayout widgetFonts = section(list, 0);
                    action(widgetFonts, R.drawable.ic_material_open_app, R.string.widget_app,
                            WidgetLaunchActivity.label(activity, settings.widgetApp()), this::chooseWidgetApp);
                    toggle(widgetFonts, R.drawable.ic_material_text_fields,
                            R.string.widget_clock_nunito, R.string.widget_clock_nunito_hint,
                            settings.widgetClockBlack(), enabled -> {
                                settings.setWidgetClockBlack(enabled);
                                widgetPreview.refresh();
                                ClockWidgets.refreshAll(activity);
                            });
                    toggle(widgetFonts, R.drawable.ic_material_text_fields,
                            R.string.widget_nunito_800, R.string.widget_nunito_hint,
                            settings.widgetExtraBold(), enabled -> {
                                settings.setWidgetExtraBold(enabled);
                                widgetPreview.refresh();
                                ClockWidgets.refreshAll(activity);
                            });
                    if (Build.VERSION.SDK_INT >= 31) {
                        action(widgetFonts, R.drawable.ic_material_schedule, R.string.widget_exact_alarm,
                                string(R.string.widget_exact_alarm_hint), () -> {
                                    Intent intent = new Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:" + activity.getPackageName()));
                                    try { activity.startActivity(intent); }
                                    catch (ActivityNotFoundException missing) { toast(R.string.widget_alarm_unavailable); }
                                });
                    }
                    break;
                case ABOUT: addAbout(list); break;
            }
        }
        scroll = panes.show(category.icon, showFont ? R.string.font_settings : category.title,
                showFont ? this::navigateUp : null, pinned, list, animate);
        ScrollView current = scroll;
        if (offset > 0) current.post(() -> current.scrollTo(0, offset));
    }

    private void addAbout(LinearLayout list) {
        LinearLayout identity = ui.column();
        identity.setGravity(Gravity.CENTER);
        ui.inset(identity, 12, 24, 12, 26);
        ImageView logo = new ImageView(ui.context);
        logo.setImageResource(activity.getApplicationInfo().icon);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        identity.addView(logo, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(84)));
        TextView name = ui.text(string(R.string.app_name), 24, ui.ink, true);
        name.setGravity(Gravity.CENTER);
        ui.inset(name, 0, 12, 0, 0);
        ui.heading(name);
        identity.addView(name);
        list.addView(identity);

        LinearLayout info = section(list, 0);
        LinearLayout versionRow = ui.settingRow(string(R.string.app_version), ReleaseChecker.installedName(activity));
        prependIcon(versionRow, R.drawable.ic_material_sell);
        addRow(info, versionRow);
        action(info, R.drawable.ic_material_info, R.string.settings_attribution,
                string(R.string.settings_attribution_summary), this::showAttribution);
        action(info, R.drawable.ic_material_privacy_tip, R.string.settings_privacy_policy, null,
                () -> openLink(REPOSITORY_FILES + "docs/PRIVACY_POLICY.md"));
        action(info, R.drawable.ic_material_gavel, R.string.settings_open_source_license, null,
                () -> openLink(REPOSITORY_FILES + "LICENSE"));
    }

    private LinearLayout section(LinearLayout list, int title) {
        if (title != 0) {
            TextView heading = ui.text(string(title), 14, ui.primary, true);
            ui.heading(heading);
            ui.inset(heading, 8, 8, 8, 6);
            list.addView(heading);
        }
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(ui.panel, 22));
        card.setClipToOutline(true);
        list.addView(card, new LinearLayout.LayoutParams(-1, -2));
        return card;
    }

    private void addClock(LinearLayout list) {
        LinearLayout card = section(list, 0);
        toggle(card, R.drawable.ic_material_language, R.string.settings_local_zone, 0, settings.useDeviceZone(), picked -> {
            settings.setUseDeviceZone(picked);
            changed(true);
        });
        String zoneSummary = settings.useDeviceZone()
                ? string(R.string.settings_zone_current_device, settings.clockZone().getID()) : settings.zoneId();
        action(card, R.drawable.ic_material_language, R.string.settings_choose_zone, zoneSummary, this::showZonePicker);
        toggle(card, R.drawable.ic_material_schedule, R.string.settings_hour_24, R.string.settings_hour_formats, settings.use24Hour(), settings::setUse24Hour, false);
        toggle(card, R.drawable.ic_material_timelapse, R.string.settings_seconds, 0, settings.showSeconds(), settings::setShowSeconds, false);
        toggle(card, R.drawable.ic_material_date_range, R.string.settings_date, 0, settings.showDate(), settings::setShowDate, false);
    }

    private void addWeather(LinearLayout list) {
        LinearLayout card = section(list, 0);
        action(card, R.drawable.ic_material_search, R.string.settings_search_region, settings.region().name, this::showSearch);
        action(card, R.drawable.ic_material_place, R.string.settings_location, string(R.string.settings_location_hint), this::requestLocation);
        action(card, R.drawable.ic_material_refresh, R.string.settings_update_interval, string(R.string.settings_interval_format, settings.refreshMinutes()), () -> {
            int[] intervals = SettingsStore.REFRESH_OPTIONS;
            String[] labels = new String[intervals.length];
            int current = 0;
            for (int i = 0; i < intervals.length; i++) {
                labels[i] = string(R.string.settings_interval_format, intervals[i]);
                if (intervals[i] == settings.refreshMinutes()) current = i;
            }
            choose(R.string.settings_update_interval, labels, current, picked -> settings.setRefreshMinutes(intervals[picked]));
        });
        action(card, R.drawable.ic_material_thermostat, R.string.settings_units, string(settings.fahrenheit() ? R.string.settings_fahrenheit : R.string.settings_celsius),
                () -> choose(R.string.settings_units, strings(R.string.settings_celsius, R.string.settings_fahrenheit),
                        settings.fahrenheit() ? 1 : 0, picked -> settings.setFahrenheit(picked == 1)));
    }

    private void addBackground(LinearLayout list) {
        LinearLayout card = section(list, R.string.settings_background);
        toggle(card, R.drawable.ic_material_wallpaper, R.string.settings_background_enabled, 0, settings.backgroundEnabled(), settings::setBackgroundEnabled, false);
        toggle(card, R.drawable.ic_material_tune, R.string.settings_background_auto, R.string.settings_background_auto_hint,
                settings.autoBackground(), settings::setAutoBackground, false);
        toggle(card, R.drawable.ic_material_animation, R.string.settings_background_animations, R.string.settings_background_animations_hint,
                settings.animationsEnabled(), settings::setAnimationsEnabled, false);
        action(card, R.drawable.ic_material_photo, R.string.settings_background_common, settingsImages.slotSummary(BackgroundImages.COMMON),
                () -> settingsImages.showSlot(BackgroundImages.COMMON));
        action(card, R.drawable.ic_material_photo, R.string.settings_background_variants, string(R.string.settings_background_variants_hint), settingsImages::showSlots);
        addRow(card, brightnessRow());
        action(card, R.drawable.ic_material_restore, R.string.settings_background_reset_all, null, settingsImages::confirmResetAll);
    }

    private LinearLayout brightnessRow() {
        LinearLayout controls = ui.column();
        ui.inset(controls, 18, 14, 18, 8);
        LinearLayout titleRow = ui.row();
        TextView title = ui.text(string(R.string.settings_background_brightness), 16, ui.ink, true);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = ui.text(string(R.string.settings_background_brightness_value, settings.brightness()), 14, ui.primary, true);
        titleRow.addView(value);
        prependIcon(titleRow, R.drawable.ic_material_brightness_6);
        controls.addView(titleRow);
        Slider seek = ui.slider(R.string.settings_background_brightness, 0, 100, settings.brightness());
        seek.addOnChangeListener((bar, amount, fromUser) -> {
            if (!fromUser) return;
            int progress = Math.round(amount);
            value.setText(string(R.string.settings_background_brightness_value, progress));
            settings.setBrightness(progress);
        });
        controls.addView(seek, new LinearLayout.LayoutParams(-1, ui.dp(48)));
        return controls;
    }

    private PanelRatioPreview addRatio(LinearLayout list, PanelRatio target) {
        PanelRatioPreview preview = new PanelRatioPreview(activity, settings, target, weather.current());
        PanelRatioEditor editor = new PanelRatioEditor(ui, target, preview, preview::applyRatio);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = ui.dp(12);
        list.addView(editor, params);
        return preview;
    }

    private void addAppearance(LinearLayout list) {
        addRatio(list, PanelRatio.APP);
        LinearLayout card = section(list, 0);
        toggle(card, R.drawable.ic_material_animation, R.string.motion_setting, R.string.motion_hint,
                settings.motionEnabled(), settings::setMotionEnabled, true);
        toggle(card, R.drawable.ic_material_settings, R.string.haptics_setting, R.string.haptics_hint,
                settings.hapticsEnabled(), settings::setHapticsEnabled, true);
        String[] modes = {SettingsStore.SYSTEM, SettingsStore.LIGHT, SettingsStore.DARK};
        String[] labels = strings(R.string.settings_theme_system, R.string.settings_theme_light, R.string.settings_theme_dark);
        int current = SettingsStore.DARK.equals(settings.themeMode()) ? 2
                : SettingsStore.LIGHT.equals(settings.themeMode()) ? 1 : 0;
        action(card, R.drawable.ic_material_palette, R.string.settings_theme, labels[current], () -> choose(R.string.settings_theme, labels, current,
                picked -> settings.setThemeMode(modes[picked])));
        action(card, R.drawable.ic_material_text_fields, R.string.font_settings, string(R.string.font_summary), () -> {
            showFont = true;
            render(true, false, 0);
        });
    }

    private void addDisplay(LinearLayout list) {
        LinearLayout card = section(list, 0);
        action(card, R.drawable.ic_material_preview, R.string.saver_title, string(R.string.saver_summary),
                () -> activity.startActivity(new Intent(activity, ScreenSaverSettingsActivity.class)));
        toggle(card, R.drawable.ic_material_wb_sunny, R.string.settings_awake, R.string.settings_awake_hint, settings.keepAwake(), settings::setKeepAwake, false);
        toggle(card, R.drawable.ic_material_fullscreen, R.string.settings_full_screen, R.string.settings_full_screen_hint, settings.fullScreen(), settings::setFullScreen, false);
        toggle(card, R.drawable.ic_material_visibility, R.string.settings_status_bar, 0, !settings.hideStatus(), enabled -> settings.setHideStatus(!enabled), false);
        toggle(card, R.drawable.ic_material_aspect_ratio, R.string.settings_navigation_bar, 0, !settings.hideNavigation(), enabled -> settings.setHideNavigation(!enabled), false);
        toggle(card, R.drawable.ic_material_desktop_windows, R.string.settings_burn_in, R.string.settings_burn_in_hint, settings.burnIn(), settings::setBurnIn, false);
    }

    interface SwitchChoice { void set(boolean value); }

    private void toggle(LinearLayout card, int icon, int title, int summary, boolean checked, SwitchChoice toggle) {
        String label = string(title);
        String details = summary == 0 ? null : string(summary);
        LinearLayout row = ui.settingRow(label, details);
        prependIcon(row, icon);
        row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.getChildAt(1).setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        MaterialSwitch control = ui.switchView(details == null ? label : label + "。" + details, checked);
        control.setHapticFeedbackEnabled(false);
        control.setOnCheckedChangeListener((view, value) -> {
            toggle.set(value);
            ui.feedback(root);
            if (!settings.motionEnabled()) control.jumpDrawablesToCurrentState();
        });
        row.addView(control, new LinearLayout.LayoutParams(-2, ui.dp(48)));
        row.setOnClickListener(view -> control.toggle());
        row.setBackground(ui.clickable(Color.TRANSPARENT, 16));
        addRow(card, row);
    }

    private void toggle(LinearLayout card, int icon, int title, int summary, boolean checked, SwitchChoice toggle, boolean rebuild) {
        toggle(card, icon, title, summary, checked, value -> {
            toggle.set(value);
            changed(rebuild);
        });
    }

    private void action(LinearLayout card, int icon, int title, String summary, Runnable selected) {
        LinearLayout row = ui.actionRow(string(title), summary, selected);
        prependIcon(row, icon);
        addRow(card, row);
    }

    private void prependIcon(LinearLayout row, int glyph) {
        boolean accent = (glyph == category.icon || glyph == R.drawable.ic_material_language
                || glyph == R.drawable.ic_material_text_fields || glyph == R.drawable.ic_material_place);
        MaterialIcon icon = ui.icon(glyph, accent ? ui.onSoft : ui.onSecondary, accent ? ui.soft : ui.secondary, 9);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ui.dp(38), ui.dp(38));
        lp.setMarginEnd(ui.dp(12));
        row.addView(icon, 0, lp);
    }

    void addRow(LinearLayout card, View row) {
        if (card.getClipToOutline()) {
            row.setBackground(row.isClickable() ? ui.clickable(ui.card, 5) : ui.shape(ui.card, 5));
        }
        if (card.getChildCount() > 0) {
            View gap = new View(ui.context);
            gap.setBackgroundColor(ui.panel);
            card.addView(gap, new LinearLayout.LayoutParams(-1, ui.dp(2)));
        }
        card.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void choose(int title, String[] options, int current, IndexChoice onSelected) {
        LinearLayout content = ui.column();
        for (int i = 0; i < options.length; i++) {
            int position = i;
            MaterialRadioButton option = new MaterialRadioButton(ui.context);
            option.setText(options[i]);
            option.setChecked(i == current);
            option.setMinimumHeight(ui.dp(48));
            option.setOnClickListener(v -> {
                dismissDialog();
                onSelected.choose(position);
                changed(true);
            });
            content.addView(option);
        }
        appendDialogButton(content, R.string.settings_cancel, false, this::dismissDialog);
        showDialog(string(title), content);
    }

    private void chooseWidgetApp() {
        LinearLayout content = ui.column();
        TextView loading = ui.text(string(R.string.widget_app_loading), 15, ui.muted, false);
        content.addView(loading);
        Dialog owner = showDialog(string(R.string.widget_app), content);
        android.content.Context app = activity.getApplicationContext();
        java.util.concurrent.FutureTask<Void> query = new java.util.concurrent.FutureTask<>(() -> {
            java.util.List<WidgetLaunchActivity.Entry> entries = WidgetLaunchActivity.apps(app);
            activity.runOnUiThread(() -> {
                if (!isActive(owner)) return;
                dismissDialog();
                String[] labels = new String[entries.size()];
                int selected = 0;
                for (int i = 0; i < entries.size(); i++) {
                    WidgetLaunchActivity.Entry entry = entries.get(i);
                    labels[i] = entry.label;
                    if (entry.packageName.equals(settings.widgetApp())) selected = i;
                }
                dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(ui.context)
                        .setTitle(R.string.widget_app)
                        .setSingleChoiceItems(labels, selected, (picker, index) -> {
                            settings.setWidgetApp(entries.get(index).packageName);
                            dismissDialog();
                            ClockWidgets.refreshAll(activity);
                            rebuild();
                        })
                        .setNegativeButton(R.string.settings_cancel, null).create();
                ui.show(dialog);
            });
        }, null);
        owner.setOnDismissListener(ignored -> query.cancel(true));
        new Thread(query, "widget-apps").start();
    }

    private void showZonePicker() {
        LinearLayout content = ui.column();
        EditText input = input(content, R.string.settings_zone_hint, EditorInfo.IME_ACTION_DONE);

        SettingsZones zones = new SettingsZones(activity, ui, settings.zoneId());
        FrameLayout listFrame = new FrameLayout(activity);
        ListView list = new ListView(activity);
        list.setAdapter(zones);
        list.setNestedScrollingEnabled(true);
        list.setDivider(null);
        list.setOnItemClickListener((parent, view, position, id) -> {
            dismissDialog();
            settings.setZoneId(zones.selection(position));
            changed(true);
        });
        listFrame.addView(list, new FrameLayout.LayoutParams(-1, -1));
        TextView empty = ui.text(string(R.string.settings_zone_none), 14, ui.muted, false);
        ui.inset(empty, 4, 12, 4, 0);
        listFrame.addView(empty, new FrameLayout.LayoutParams(-1, -2));
        list.setEmptyView(empty);
        content.addView(listFrame, new LinearLayout.LayoutParams(-1, ui.listHeight()));
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) { zones.filter(value); }
            @Override public void afterTextChanged(Editable value) { }
        });
        appendDialogButton(content, R.string.settings_cancel, false, this::dismissDialog);
        showDialog(string(R.string.settings_choose_zone), content);
    }

    private void showSearch() {
        LinearLayout content = ui.column();
        EditText input = input(content, R.string.settings_search_hint, EditorInfo.IME_ACTION_SEARCH);
        LinearLayout results = ui.column();
        ScrollView resultScroll = ui.scroll(results);
        final Dialog[] owner = new Dialog[1];
        final int[] generation = {0};
        Runnable submit = () -> {
            String query = input.getText().toString().trim();
            int request = ++generation[0];
            if (query.codePointCount(0, query.length()) < 2) {
                message(results, R.string.settings_search_start);
                return;
            }
            InputMethodManager keyboard = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
            message(results, R.string.settings_search_loading);
            String language = Locale.forLanguageTag(string(R.string.clock_locale_tag)).getLanguage();
            weather.search(query, language, (matches, failed) -> {
                if (!isActive(owner[0]) || request != generation[0]) return;
                if (failed || matches.isEmpty()) {
                    message(results, failed ? R.string.settings_search_failed : R.string.settings_search_none);
                    return;
                }
                results.removeAllViews();
                for (Region match : matches) {
                    String detail = match.detail.isEmpty() ? match.zoneId : match.detail;
                    addRow(results, ui.actionRow(match.name, detail, () -> {
                        dismissDialog();
                        settings.setRegion(match);
                        changed(true);
                    }));
                }
                resultScroll.scrollTo(0, 0);
            });
        };
        input.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            submit.run();
            return true;
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence value, int start, int before, int count) {
                generation[0]++;
                message(results, value.length() < 2 ? R.string.settings_search_start : R.string.settings_search_submit_hint);
            }
            @Override public void afterTextChanged(Editable value) { }
        });
        appendDialogButton(content, R.string.settings_search_action, true, submit);
        message(results, R.string.settings_search_start);
        content.addView(resultScroll, new LinearLayout.LayoutParams(-1, ui.listHeight()));
        appendDialogButton(content, R.string.settings_cancel, false, this::dismissDialog);
        owner[0] = showDialog(string(R.string.settings_search_region), content);
    }

    private EditText input(LinearLayout content, int hint, int imeAction) {
        TextInputLayout field = new TextInputLayout(ui.context);
        field.setHint(hint);
        TextInputEditText input = new TextInputEditText(field.getContext());
        input.setSingleLine(true);
        input.setImeOptions(imeAction);
        field.addView(input);
        content.addView(field);
        return input;
    }

    private void message(LinearLayout results, int resource) {
        results.removeAllViews();
        TextView view = ui.text(string(resource), 14, ui.muted, false);
        ui.inset(view, 4, 12, 4, 8);
        view.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        results.addView(view);
        if (resource == R.string.settings_search_loading && settings.motionEnabled()) {
            LinearProgressIndicator progress = new LinearProgressIndicator(ui.context);
            progress.setIndeterminate(true);
            results.addView(progress);
        }
    }

    private void requestLocation() {
        if (location.hasPermission()) {
            locate();
        } else if (Build.VERSION.SDK_INT >= 23) {
            activity.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, LOCATION_REQUEST);
        } else {
            toast(R.string.settings_location_denied);
        }
    }

    private void locate() {
        LinearLayout content = ui.column();
        TextView status = ui.text(string(R.string.settings_location_loading), 15, ui.muted, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(status);
        LinearProgressIndicator progress = new LinearProgressIndicator(ui.context);
        progress.setIndeterminate(true);
        if (settings.motionEnabled()) content.addView(progress);
        appendDialogButton(content, R.string.settings_cancel, false, this::dismissDialog);
        Dialog owner = showDialog(string(R.string.settings_location), content);
        locationDialog = owner;
        owner.setOnDismissListener(ignored -> {
            if (locationDialog == owner) {
                locationDialog = null;
                location.cancel();
            }
        });
        location.locate(found -> {
            if (!isActive(owner)) return;
            if (found == null) {
                progress.setVisibility(View.GONE);
                status.setText(R.string.settings_location_failed);
                return;
            }
            double latitude = Math.round(found.getLatitude() * 100) / 100.0;
            double longitude = Math.round(found.getLongitude() * 100) / 100.0;
            settings.setRegion(new Region(string(R.string.settings_location_name), latitude, longitude, TimeZone.getDefault().getID()));
            dismissDialog();
            changed(true);
        });
    }

    private void showAttribution() {
        LinearLayout content = ui.column();
        content.addView(ui.actionRow(string(R.string.settings_attribution_weather), null,
                () -> openLink("https://open-meteo.com/")));
        addRow(content, ui.actionRow(string(R.string.settings_attribution_license), null,
                () -> openLink("https://creativecommons.org/licenses/by/4.0/")));
        addRow(content, ui.actionRow(string(R.string.settings_attribution_geonames), null,
                () -> openLink("https://www.geonames.org/")));
        TextView changes = ui.text(string(R.string.settings_attribution_changes), 14, ui.muted, false);
        ui.inset(changes, 4, 8, 4, 8);
        content.addView(changes);
        appendDialogButton(content, R.string.settings_close, false, this::dismissDialog);
        showDialog(string(R.string.settings_attribution), content);
    }

    private void openLink(String url) {
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException missing) {
            toast(R.string.settings_browser_missing);
        }
    }

    Dialog showDialog(String title, LinearLayout content) {
        dismissDialog();
        content.setFocusableInTouchMode(true);
        content.requestFocus();
        dialog = ui.createDialog(title, content);
        ui.show(dialog);
        return dialog;
    }

    void dismissDialog() {
        Dialog current = dialog;
        dialog = null;
        if (current != null) current.dismiss();
    }

    boolean isActive(Dialog candidate) {
        return !disposed && candidate != null && dialog == candidate && candidate.isShowing();
    }

    boolean isDisposed() { return disposed; }
    Activity activity() { return activity; }
    SettingsStore settings() { return settings; }
    SettingsWidgets widgets() { return ui; }

    Button appendDialogButton(LinearLayout content, int label, boolean filled, Runnable action) {
        Button button = ui.button(string(label), filled, action);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
        params.gravity = Gravity.END;
        params.topMargin = ui.dp(8);
        content.addView(button, params);
        return button;
    }

    void changed(boolean rebuild) {
        if (activity.isDestroyed()) return;
        if (rebuild) rebuild();
        onChange.run();
    }

    String string(int id, Object... values) {
        return values.length == 0 ? activity.getString(id) : activity.getString(id, values);
    }

    private String[] strings(int... ids) {
        String[] values = new String[ids.length];
        for (int i = 0; i < ids.length; i++) values[i] = string(ids[i]);
        return values;
    }

    void toast(int message) {
        Snackbar.make(ui.context, root, string(message), Snackbar.LENGTH_LONG).show();
    }
}
