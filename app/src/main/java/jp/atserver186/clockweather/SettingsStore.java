package jp.atserver186.clockweather;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.TimeZone;

public final class SettingsStore {
    public static final int[] REFRESH_OPTIONS = {15, 30, 60, 120, 180};
    public static final String SYSTEM = "system";
    public static final String LIGHT = "light";
    public static final String DARK = "dark";

    private static final Set<String> ZONES = new HashSet<>(Arrays.asList(TimeZone.getAvailableIDs()));
    private final SharedPreferences values;

    public SettingsStore(Context context) {
        values = context.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    public boolean useDeviceZone() { return values.getBoolean("device_zone", true); }
    public void setUseDeviceZone(boolean enabled) { put("device_zone", enabled); }

    public String zoneId() {
        String saved = values.getString("zone_id", "Asia/Tokyo");
        return ZONES.contains(saved) ? saved : "Asia/Tokyo";
    }

    public void setZoneId(String zoneId) {
        if (ZONES.contains(zoneId)) {
            values.edit().putString("zone_id", zoneId).putBoolean("device_zone", false).apply();
        }
    }

    public TimeZone clockZone() {
        return useDeviceZone() ? TimeZone.getDefault() : TimeZone.getTimeZone(zoneId());
    }

    public boolean use24Hour() { return values.getBoolean("hour_24", true); }
    public void setUse24Hour(boolean enabled) { put("hour_24", enabled); }
    public boolean showSeconds() { return values.getBoolean("seconds", false); }
    public void setShowSeconds(boolean enabled) { put("seconds", enabled); }
    public boolean showDate() { return values.getBoolean("date", true); }
    int clockPercent(PanelRatio target) {
        return PanelRatio.normalize(values.getInt(target.key, PanelRatio.DEFAULT));
    }

    void setClockPercent(PanelRatio target, int percent) {
        values.edit().putInt(target.key, PanelRatio.normalize(percent)).apply();
    }

    boolean useBoldFont() { return values.getBoolean("nunito_black", false); }
    String widgetApp() { return values.getString("widget_app", ""); }
    void setWidgetApp(String packageName) { values.edit().putString("widget_app", packageName).apply(); }

    boolean widgetExtraBold() { return values.getBoolean("widget_nunito_800", false); }
    // Keep the historical preference key so existing clock widget selections survive upgrades.
    boolean widgetClockBlack() { return values.getBoolean("widget_clock_nunito_800", widgetExtraBold() || useBoldFont()); }
    void setWidgetClockBlack(boolean enabled) { put("widget_clock_nunito_800", enabled); }
    void setWidgetExtraBold(boolean enabled) {
        // Keep the previous shared choice when the weather preference first changes.
        values.edit().putBoolean("widget_clock_nunito_800", widgetClockBlack())
                .putBoolean("widget_nunito_800", enabled).apply();
    }
    void setUseBoldFont(boolean enabled) { put("nunito_black", enabled); }
    public void setShowDate(boolean enabled) { put("date", enabled); }

    private String fontKey(boolean date, ClockFont axis) {
        return (date ? "font_date_" : "font_time_") + axis.tag;
    }

    int fontValue(boolean date, ClockFont axis) {
        return axis.clamp(values.getInt(fontKey(date, axis), axis.normal));
    }

    void setFontValue(boolean date, ClockFont axis, int value) {
        values.edit().putInt(fontKey(date, axis), axis.clamp(value)).apply();
    }

    void resetFont(boolean date) {
        SharedPreferences.Editor edit = values.edit();
        for (ClockFont axis : ClockFont.values()) edit.remove(fontKey(date, axis));
        edit.apply();
    }

    public Region region() {
        String name = values.getString("region_name", null);
        if (name == null) return Region.DEFAULT;
        double lat = Double.longBitsToDouble(values.getLong("region_lat", 0));
        double lon = Double.longBitsToDouble(values.getLong("region_lon", 0));
        return new Region(name, lat, lon, values.getString("region_zone", null), values.getString("region_detail", ""));
    }

    public void setRegion(Region region) {
        values.edit().putString("region_name", region.name)
                .putLong("region_lat", Double.doubleToLongBits(region.latitude))
                .putLong("region_lon", Double.doubleToLongBits(region.longitude))
                .putString("region_zone", region.zoneId).putString("region_detail", region.detail).apply();
    }

    public int refreshMinutes() { return values.getInt("refresh_minutes", 30); }

    public void setRefreshMinutes(int minutes) {
        for (int option : REFRESH_OPTIONS) {
            if (minutes == option) {
                values.edit().putInt("refresh_minutes", minutes).apply();
                return;
            }
        }
    }

    public boolean fahrenheit() { return values.getBoolean("fahrenheit", false); }
    public void setFahrenheit(boolean enabled) { put("fahrenheit", enabled); }
    public boolean backgroundEnabled() { return values.getBoolean("background", true); }
    public void setBackgroundEnabled(boolean enabled) { put("background", enabled); }
    public boolean autoBackground() { return values.getBoolean("auto_background", true); }
    public void setAutoBackground(boolean enabled) { put("auto_background", enabled); }
    boolean motionEnabled() { return values.getBoolean("ui_motion", android.os.Build.VERSION.SDK_INT >= 29); }
    void setMotionEnabled(boolean enabled) { put("ui_motion", enabled); }
    boolean hapticsEnabled() { return values.getBoolean("ui_haptics", android.os.Build.VERSION.SDK_INT >= 29); }
    void setHapticsEnabled(boolean enabled) { put("ui_haptics", enabled); }

    public boolean animationsEnabled() { return values.getBoolean("animations", true); }
    public void setAnimationsEnabled(boolean enabled) { put("animations", enabled); }

    public int brightness() { return values.getInt("brightness", 85); }

    public void setBrightness(int brightness) {
        values.edit().putInt("brightness", Math.max(0, Math.min(100, brightness))).apply();
    }

    public void resetBackgroundPreferences() {
        values.edit().remove("background").remove("auto_background").remove("animations").remove("brightness").apply();
    }

    public boolean keepAwake() { return values.getBoolean("keep_awake", false); }
    public void setKeepAwake(boolean enabled) { put("keep_awake", enabled); }
    public boolean fullScreen() { return values.getBoolean("full_screen", false); }
    public void setFullScreen(boolean enabled) { put("full_screen", enabled); }
    public boolean hideStatus() { return values.getBoolean("hide_status", false); }
    public void setHideStatus(boolean enabled) { put("hide_status", enabled); }
    public boolean hideNavigation() { return values.getBoolean("hide_navigation", false); }
    public void setHideNavigation(boolean enabled) { put("hide_navigation", enabled); }

    public String themeMode() { return values.getString("theme", SYSTEM); }

    public void setThemeMode(String mode) {
        if (LIGHT.equals(mode) || DARK.equals(mode) || SYSTEM.equals(mode)) {
            values.edit().putString("theme", mode).apply();
        }
    }

    public boolean darkMode(Context context) {
        String theme = themeMode();
        if (DARK.equals(theme)) return true;
        int nightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return SYSTEM.equals(theme) && nightMode == Configuration.UI_MODE_NIGHT_YES;
    }

    public boolean burnIn() { return values.getBoolean("burn_in", false); }
    public void setBurnIn(boolean enabled) { put("burn_in", enabled); }

    boolean saverPortrait() { return values.getBoolean("saver_portrait", false); }
    void setSaverPortrait(boolean portrait) { put("saver_portrait", portrait); }
    boolean saverBlack() { return values.getBoolean("saver_black", false); }
    void setSaverBlack(boolean black) { put("saver_black", black); }

    private void put(String key, boolean enabled) {
        values.edit().putBoolean(key, enabled).apply();
    }
}
