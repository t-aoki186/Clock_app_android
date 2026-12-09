package jp.atserver186.clockweather;

enum SettingsCategory {
    CLOCK(R.string.nav_clock, R.string.nav_clock_hint, R.drawable.ic_material_schedule),
    WEATHER(R.string.nav_weather, R.string.nav_weather_hint, R.drawable.ic_material_cloud),
    APPEARANCE(R.string.nav_appearance, R.string.nav_appearance_hint, R.drawable.ic_material_palette),
    DISPLAY(R.string.nav_display, R.string.nav_display_hint, R.drawable.ic_material_desktop_windows),
    WIDGET(R.string.nav_widget, R.string.nav_widget_hint, R.drawable.ic_material_aspect_ratio),
    ABOUT(R.string.nav_about, R.string.nav_about_hint, R.drawable.ic_material_info);

    final int title, summary, icon;

    SettingsCategory(int title, int summary, int icon) {
        this.title = title;
        this.summary = summary;
        this.icon = icon;
    }
}
