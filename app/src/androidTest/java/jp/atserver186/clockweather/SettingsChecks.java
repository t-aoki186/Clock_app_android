package jp.atserver186.clockweather;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.TimeZone;

final class SettingsChecks {
    static void run(Context context) {
        SharedPreferences prefs = context.getSharedPreferences("settings-checks", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        Context isolated = new ContextWrapper(context) {
            @Override public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }
        };

        try {
            SettingsStore first = new SettingsStore(isolated);
            for (PanelRatio target : PanelRatio.values()) {
                expect(first.clockPercent(target) == 55, "initial " + target + " ratio");
            }
            first.setClockPercent(PanelRatio.APP, 39);
            first.setClockPercent(PanelRatio.WIDGET, 105);
            first.setClockPercent(PanelRatio.SAVER, 25);
            SettingsStore restored = new SettingsStore(isolated);
            expect(restored.clockPercent(PanelRatio.APP) == 40 && restored.clockPercent(PanelRatio.WIDGET) == 70
                    && restored.clockPercent(PanelRatio.SAVER) == 30, "independent, bounded clock percentages");
            expect(!first.saverPortrait() && !first.saverBlack(), "default landscape live dream");
            first.setSaverPortrait(true);
            first.setSaverBlack(true);
            SettingsStore dream = new SettingsStore(isolated);
            expect(dream.saverPortrait() && dream.saverBlack(), "saved dream style and orientation");
            expect(dream.backgroundEnabled(), "pure black does not disable the dashboard background");
            boolean defaultFeedback = android.os.Build.VERSION.SDK_INT >= 29;
            expect(first.motionEnabled() == defaultFeedback && first.hapticsEnabled() == defaultFeedback, "feedback defaults");
            first.setMotionEnabled(!defaultFeedback);
            expect(new SettingsStore(isolated).motionEnabled() != defaultFeedback && first.hapticsEnabled() == defaultFeedback,
                    "independent motion override");
            first.setHapticsEnabled(!defaultFeedback);
            expect(new SettingsStore(isolated).hapticsEnabled() != defaultFeedback, "persistent haptics override");
            expect(first.useDeviceZone() && first.clockZone().equals(TimeZone.getDefault()), "device timezone default");
            expect(first.use24Hour() && !first.showSeconds() && first.showDate(), "clock defaults");
            expect(first.region().cacheKey().equals(Region.DEFAULT.cacheKey()), "initial forecast location");
            expect(first.refreshMinutes() == 30 && !first.fahrenheit(), "forecast defaults");

            first.setZoneId("America/New_York");
            first.setUse24Hour(false);
            first.setShowSeconds(true);
            first.setShowDate(false);
            first.setRegion(new Region("Paris", 48.85, 2.35, "Europe/Paris", "France"));
            first.setRefreshMinutes(120);
            first.setRefreshMinutes(1);
            first.setFahrenheit(true);
            first.setBackgroundEnabled(false);
            first.setAutoBackground(false);
            first.setAnimationsEnabled(false);
            first.setBrightness(110);
            first.setKeepAwake(true);
            first.setFullScreen(true);
            first.setHideStatus(false);
            first.setHideNavigation(true);
            first.setThemeMode(SettingsStore.DARK);
            first.setBurnIn(true);

            SettingsStore reopened = new SettingsStore(isolated);
            expect(!reopened.useDeviceZone() && "America/New_York".equals(reopened.zoneId()), "chosen IANA timezone persists");
            expect(!reopened.use24Hour() && reopened.showSeconds() && !reopened.showDate(), "clock choices persist");
            expect(reopened.clockZone().getOffset(epoch(Calendar.JANUARY)) == -5 * 3_600_000, "winter UTC offset");
            expect(reopened.clockZone().getOffset(epoch(Calendar.JULY)) == -4 * 3_600_000, "summer UTC offset");
            expect(reopened.region().latitude == 48.85 && reopened.region().longitude == 2.35, "region coordinates persist");
            expect("Paris".equals(reopened.region().name) && "Europe/Paris".equals(reopened.region().zoneId)
                    && "France".equals(reopened.region().detail), "region metadata persists");
            expect(reopened.refreshMinutes() == 120 && reopened.fahrenheit(), "forecast choices persist");
            expect(!reopened.backgroundEnabled() && !reopened.autoBackground() && !reopened.animationsEnabled()
                    && reopened.brightness() == 100, "background choices persist and brightness is clamped");
            expect(reopened.keepAwake() && reopened.fullScreen() && !reopened.hideStatus() && reopened.hideNavigation()
                    && reopened.burnIn() && reopened.darkMode(isolated), "display choices persist independently");

            reopened.resetBackgroundPreferences();
            reopened.setUseDeviceZone(true);
            reopened.setThemeMode(SettingsStore.LIGHT);
            expect(reopened.backgroundEnabled() && reopened.autoBackground() && reopened.animationsEnabled()
                    && reopened.brightness() == 85, "background reset restores defaults");
            expect(reopened.clockZone().equals(TimeZone.getDefault()) && !reopened.darkMode(isolated), "device zone and light mode reapply");
        } finally {
            prefs.edit().clear().commit();
        }
    }

    private static long epoch(int month) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(2026, month, 15, 12, 0, 0);
        return utc.getTimeInMillis();
    }

    private static void expect(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
