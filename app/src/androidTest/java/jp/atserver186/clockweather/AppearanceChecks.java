package jp.atserver186.clockweather;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Arrays;
import java.util.TimeZone;

final class AppearanceChecks {
    static void run(Activity activity) throws Exception {
        require(activity.getRequestedOrientation() == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, "manifest orientation");
        View decor = activity.getWindow().getDecorView();
        require(ancestorWithClick(label(decor, activity.getString(R.string.nav_widget))).performClick(), "widget settings");
        MaterialSwitch widgetFont = find(decor, MaterialSwitch.class);
        boolean original = new SettingsStore(activity).widgetClockBlack();
        try {
            widgetFont.performClick();
            require(widgetFont.isChecked() != original && new SettingsStore(activity).widgetClockBlack() != original,
                    "widget font switch persists");
        } finally { widgetFont.setChecked(original); }
        View rail = ancestorWithClick(label(decor, activity.getString(R.string.nav_appearance)));
        require(rail.performClick(), "appearance navigation");
        SettingsStore feedback = new SettingsStore(activity);
        SharedPreferences stored = activity.getSharedPreferences("settings", Context.MODE_PRIVATE);
        boolean hadMotion = stored.contains("ui_motion"), hadHaptics = stored.contains("ui_haptics");
        boolean motion = feedback.motionEnabled(), haptics = feedback.hapticsEnabled();
        try {
            ancestorWithClick(label(decor, activity.getString(R.string.motion_setting))).performClick();
            require(feedback.motionEnabled() != motion && feedback.hapticsEnabled() == haptics, "motion switch");
            ancestorWithClick(label(decor, activity.getString(R.string.haptics_setting))).performClick();
            require(feedback.hapticsEnabled() != haptics
                    && activity.findViewById(R.id.dashboard).isHapticFeedbackEnabled() != haptics, "dashboard haptics");
        } finally {
            ancestorWithClick(label(decor, activity.getString(R.string.motion_setting))).performClick();
            ancestorWithClick(label(decor, activity.getString(R.string.haptics_setting))).performClick();
            SharedPreferences.Editor restore = stored.edit();
            if (!hadMotion) restore.remove("ui_motion");
            if (!hadHaptics) restore.remove("ui_haptics");
            restore.apply();
        }
        require(ancestorWithClick(label(decor, activity.getString(R.string.font_settings))).performClick(), "font editor navigation");
        require(rail == ancestorWithClick(label(decor, activity.getString(R.string.nav_appearance))), "navigation must remain mounted");
        Slider live = find(decor, Slider.class);
        require(new SettingsStore(activity).useBoldFont() ? live == null
                : live != null && live.isEnabled() == ClockFont.VARIABLE, "active font axis controls");
        require(label(decor, activity.getString(R.string.font_preview_time)) != null, "time preview");
        ancestorWithClick(label(decor, activity.getString(R.string.font_date))).performClick();
        require(label(decor, activity.getString(R.string.font_preview_date)) != null, "date preview");
        activity.onBackPressed();
        require(label(decor, activity.getString(R.string.font_settings)) != null, "back to appearance");

        SharedPreferences prefs = activity.getSharedPreferences("font-checks", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        Context isolated = new ContextWrapper(activity) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
        };
        try {
            SettingsStore settings = new SettingsStore(isolated);
            SettingsWidgets ui = new SettingsWidgets(activity, true);
            FontEditor editor = new FontEditor(ui, settings, () -> {}, false);
            LinearLayout controls = ui.column();
            editor.populate(controls);
            int[] normal = render(editor.preview);
            boolean ink = false;
            for (int pixel : normal) if (pixel != Color.TRANSPARENT) ink = true;
            require(ink, "preview contains ink");
            find(controls, MaterialSwitch.class).performClick();
            require(new SettingsStore(isolated).useBoldFont(), "Nunito choice persists");
            require(!Arrays.equals(normal, render(editor.preview)), "Nunito changes rendered digits");
            find(controls, MaterialSwitch.class).performClick();
            require(Arrays.equals(normal, render(editor.preview)), "original glyphs restored");
            for (ClockFont axis : ClockFont.values()) {
                int extreme = axis == ClockFont.SLANT ? axis.min : axis.max;
                if (ClockFont.VARIABLE) {
                    Slider slider = slider(controls, activity.getString(axis.label));
                    slider.setValue(extreme);
                    require(settings.fontValue(false, axis) == extreme, "slider saves " + axis.tag);
                    ClockFont.apply(editor.preview, settings, false);
                    require(!Arrays.equals(normal, render(editor.preview)), "glyph shape changes for " + axis.tag);
                    ClockFont.apply(editor.preview, settings, true);
                    require(Arrays.equals(normal, render(editor.preview)), "independent date axes " + axis.tag);
                    settings.resetFont(false);
                }
                settings.setFontValue(false, axis, extreme);
                require(new SettingsStore(isolated).fontValue(false, axis) == extreme, "reopen " + axis.tag);
                settings.resetFont(false);
            }
            settings.setFontValue(false, ClockFont.WIDTH, 151);
            settings.setFontValue(false, ClockFont.WEIGHT, 1000);
            settings.setFontValue(false, ClockFont.SLANT, -10);
            settings.setFontValue(true, ClockFont.WIDTH, 151);
            ClockPanel panel = new ClockPanel(activity);
            for (boolean bold : new boolean[]{false, true}) {
                settings.setUseBoldFont(bold);
                panel.applyFonts(settings);
                for (boolean hours24 : new boolean[]{false, true}) {
                    panel.configure(TimeZone.getTimeZone("Asia/Tokyo"), hours24, true, true);
                    panel.tick(1767522845000L); // 19:34:05 in Tokyo, or 7:34:05 in 12-hour mode.
                    for (int widthDp : new int[]{160, 270, 500}) {
                        int w = ui.dp(widthDp);
                        panel.fit(w, true);
                        panel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), 0);
                        panel.layout(0, 0, w, panel.getMeasuredHeight());
                        verifyLines(panel, 0, w);
                        FittedClockText time = find(panel, FittedClockText.class);
                        TextView seconds = (TextView) label(panel, "05");
                        require(seconds != null && Math.abs(seconds.getTextSize() / time.getTextSize() - .34f) < .02f,
                                "seconds scale with the time");
                        require(baselineInPanel(time) == baselineInPanel(seconds), "seconds align with minutes");
                        if (!hours24) require(time.getWidth() < time.idealWidth(time.getTextSize()),
                                "single-digit hour leaves no empty digit before seconds");
                    }
                }
            }
        } finally { prefs.edit().clear().commit(); }
    }

    // Start on Appearance. Exercise the scheduled UI callback in a real attached window.
    static void verifyLive(Instrumentation test, Activity activity, boolean capture) throws Throwable {
        View decor = activity.getWindow().getDecorView();
        SettingsStore store = new SettingsStore(activity);
        verifyRatios(test, activity, capture);
        int initial = store.fontValue(false, ClockFont.WIDTH);
        boolean adjustable = ClockFont.VARIABLE && !store.useBoldFont();
        int adjusted = initial == ClockFont.WIDTH.max ? ClockFont.WIDTH.min : ClockFont.WIDTH.max;
        String key = "font_time_wdth";
        SharedPreferences prefs = activity.getSharedPreferences("settings", Context.MODE_PRIVATE);
        boolean hadValue = prefs.contains(key);
        try {
            frame(test, decor);
            checkUi(test, () -> {
                if (capture) saveScreen(activity, "appearance");
                ancestorWithClick(label(decor, activity.getString(R.string.font_settings))).performClick();
            });
            frame(test, decor);
            checkUi(test, () -> {
                if (adjustable) slider(decor, activity.getString(R.string.font_width)).setValue(adjusted);
            });
            frame(test, decor);
            checkUi(test, () -> {
                FittedClockText preview = find(decor, FittedClockText.class);
                if (adjustable) {
                    require(preview.getFontVariationSettings().contains("'wdth' " + adjusted), "live preview width");
                    require(new SettingsStore(activity).fontValue(false, ClockFont.WIDTH) == adjusted, "live slider saved");
                }
                if (capture) saveScreen(activity, "font");
                activity.onBackPressed();
                activity.onBackPressed();
            });
            frame(test, decor);
            checkUi(test, () -> {
                FittedClockText time = find(decor, FittedClockText.class);
                if (adjustable) require(time.getFontVariationSettings().contains("'wdth' " + adjusted),
                        "dashboard width after returning");
                if (capture) saveScreen(activity, "clock");
                activity.findViewById(R.id.dashboard).performLongClick();
                if (capture) saveScreen(activity, "controls");
                View settings = match(decor, v -> activity.getString(R.string.dashboard_settings).contentEquals(
                        v.getContentDescription() == null ? "" : v.getContentDescription()));
                require(settings != null && settings.performClick(), "open settings again");
            });
            frame(test, decor);
            if (capture) checkUi(test, () -> saveScreen(activity, "settings"));
        } finally {
            if (adjustable) {
                if (hadValue) store.setFontValue(false, ClockFont.WIDTH, initial);
                else prefs.edit().remove(key).apply();
            }
        }
    }

    private static void verifyRatios(Instrumentation test, Activity activity, boolean capture) throws Throwable {
        View decor = activity.getWindow().getDecorView();
        SettingsStore settings = new SettingsStore(activity);
        int app = settings.clockPercent(PanelRatio.APP);
        int widget = settings.clockPercent(PanelRatio.WIDGET);
        try {
            checkUi(test, () -> ((Slider) decor.findViewById(R.id.panel_ratio_slider)).setValue(35));
            frame(test, decor);
            checkUi(test, () -> {
                PanelRatioPreview preview = decor.findViewById(R.id.panel_ratio_preview);
                DashboardView.Panels panels = (DashboardView.Panels) preview.getChildAt(0);
                require(settings.clockPercent(PanelRatio.APP) == 35 && settings.clockPercent(PanelRatio.WIDGET) == widget,
                        "app ratio does not affect widget");
                require(panels.clock.getWidth() < panels.weather.getWidth(), "app ratio in preview");
                if (capture) saveScreen(activity, "ratio-app");
                activity.onBackPressed();
            });
            frame(test, decor);
            checkUi(test, () -> {
                DashboardView dashboard = activity.findViewById(R.id.dashboard);
                require(dashboard.isShown() && dashboard.clock.getWidth() < dashboard.weather.getWidth(),
                        "app ratio applied to dashboard");
                if (capture) saveScreen(activity, "ratio-dashboard");
                dashboard.performLongClick();
                match(decor, v -> activity.getString(R.string.dashboard_settings).contentEquals(
                        String.valueOf(v.getContentDescription()))).performClick();
                ancestorWithClick(label(decor, activity.getString(R.string.nav_widget))).performClick();
                ((Slider) decor.findViewById(R.id.panel_ratio_slider)).setValue(65);
            });
            frame(test, decor);
            checkUi(test, () -> {
                View preview = decor.findViewById(R.id.panel_ratio_preview);
                View clock = preview.findViewById(R.id.widget_clock_slot);
                require(Math.abs(clock.getWidth() - ((View) clock.getParent()).getWidth() * .65f) <= 1,
                        "combined widget ratio in preview");
                require(settings.clockPercent(PanelRatio.WIDGET) == 65 && settings.clockPercent(PanelRatio.APP) == 35,
                        "widget ratio independent of app");
                if (capture) saveScreen(activity, "ratio-widget");
                decor.findViewById(R.id.panel_ratio_reset).performClick();
                require(settings.clockPercent(PanelRatio.WIDGET) == 55, "widget ratio reset");
                ((Slider) decor.findViewById(R.id.panel_ratio_slider)).setValue(widget);
                ancestorWithClick(label(decor, activity.getString(R.string.nav_appearance))).performClick();
                Slider slider = decor.findViewById(R.id.panel_ratio_slider);
                require(slider.getValue() == 35, "reopening appearance restores the slider");
                slider.setValue(app);
            });
        } finally {
            settings.setClockPercent(PanelRatio.APP, app);
            settings.setClockPercent(PanelRatio.WIDGET, widget);
            test.runOnMainSync(() -> ClockWidgets.refreshCombined(activity));
        }
    }

    static void frame(Instrumentation test, View decor) throws InterruptedException {
        CountDownLatch ready = new CountDownLatch(1);
        test.runOnMainSync(() -> decor.postDelayed(() -> decor.postOnAnimation(ready::countDown), 320));
        require(ready.await(30, TimeUnit.SECONDS), "frame timeout");
        test.waitForIdleSync();
    }

    interface UiCheck { void run() throws Exception; }

    static void checkUi(Instrumentation test, UiCheck check) throws Throwable {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        test.runOnMainSync(() -> {
            try { check.run(); } catch (Throwable error) { failure.set(error); }
        });
        if (failure.get() != null) throw failure.get();
    }

    private static void saveScreen(Activity activity, String name) throws Exception {
        saveView(activity, activity.getWindow().getDecorView(), name);
    }

    static void saveView(Activity activity, View view, String name) throws Exception {
        Bitmap image = Bitmap.createBitmap(view.getWidth(), view.getHeight(), Bitmap.Config.ARGB_8888);
        try (FileOutputStream file = new FileOutputStream(new File(activity.getCacheDir(), "ui-" + name + ".png"))) {
            view.draw(new Canvas(image));
            image.compress(Bitmap.CompressFormat.PNG, 100, file);
        } finally { image.recycle(); }
    }

    private static int baselineInPanel(TextView text) {
        int baseline = text.getBaseline();
        for (View v = text; !(v instanceof ClockPanel); v = (View) v.getParent()) {
            baseline += v.getTop();
        }
        return baseline;
    }

    private static void verifyLines(View view, int left, int right) {
        if (view instanceof FittedClockText) {
            TextView t = (TextView) view;
            require(left >= 0 && left + t.getWidth() <= right, "glyph view outside clock");
            require(t.getLayout().getLineCount() == 1 && t.getLayout().getLineWidth(0) <= t.getWidth() + 1, "clipped clock line");
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE) verifyLines(child, left + child.getLeft(), right);
            }
        }
    }

    private static int[] render(FittedClockText text) {
        text.setBackground(null);
        text.setTextColor(Color.WHITE);
        text.maximum(48f);
        text.measure(View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY), 0);
        text.layout(0, 0, 400, text.getMeasuredHeight());
        Bitmap bitmap = Bitmap.createBitmap(400, 100, Bitmap.Config.ARGB_8888);
        text.draw(new Canvas(bitmap));
        int[] pixels = new int[400 * 100];
        bitmap.getPixels(pixels, 0, 400, 0, 0, 400, 100);
        bitmap.recycle();
        return pixels;
    }

    private static Slider slider(View root, String desc) {
        return (Slider) match(root, v -> v instanceof Slider && desc.contentEquals(v.getContentDescription()));
    }
    private static View label(View root, String text) {
        return match(root, v -> v instanceof TextView && text.contentEquals(((TextView) v).getText()));
    }
    private static <T extends View> T find(View root, Class<T> type) {
        return type.cast(match(root, type::isInstance));
    }
    interface Matches { boolean test(View v); }
    private static View match(View root, Matches test) {
        if (root.getVisibility() != View.VISIBLE) return null;
        if (test.test(root)) return root;
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View v = match(group.getChildAt(i), test);
                if (v != null) return v;
            }
        }
        return null;
    }
    private static View ancestorWithClick(View v) {
        while (v != null && !v.isClickable()) v = (View) v.getParent();
        if (v == null) throw new AssertionError("missing action");
        return v;
    }
    private static void require(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
}
