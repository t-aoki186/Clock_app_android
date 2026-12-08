package jp.atserver186.clockweather;

import android.content.Context;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

final class SettingsZones extends BaseAdapter {
    private final List<Zone> zones = new ArrayList<>();
    private final List<Zone> filtered = new ArrayList<>();
    private final SettingsWidgets widgets;
    private final Context context;

    private static final class Zone {
        final String id;
        final String city;
        final String label;
        final String searchText;

        Zone(String id, Locale locale) {
            this.id = id;
            String cityName = id.substring(id.lastIndexOf('/') + 1).replace('_', ' ');
            if (Build.VERSION.SDK_INT >= 24) {
                String exemplar = android.icu.text.TimeZoneNames.getInstance(locale).getExemplarLocationName(id);
                if (exemplar != null) cityName = exemplar;
            }
            city = cityName;
            label = TimeZone.getTimeZone(id).getDisplayName(false, TimeZone.LONG, locale);
            searchText = normalize(id + " " + city + " " + label);
        }
    }

    SettingsZones(Context context, SettingsWidgets widgets, String selected) {
        this.widgets = widgets;
        this.context = context;
        Locale locale = Locale.forLanguageTag(context.getString(R.string.clock_locale_tag));
        for (String id : TimeZone.getAvailableIDs()) {
            if ((id.contains("/") && !id.startsWith("SystemV/")) || "UTC".equals(id)) {
                zones.add(new Zone(id, locale));
            }
        }
        Collections.sort(zones, (first, second) -> {
            if (first.id.equals(second.id)) return 0;
            if (first.id.equals(selected)) return -1;
            if (second.id.equals(selected)) return 1;
            return first.id.compareTo(second.id);
        });
        filter("");
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    void filter(CharSequence query) {
        filtered.clear();
        String needle = normalize(query.toString().trim());
        for (Zone zone : zones) if (zone.searchText.contains(needle)) filtered.add(zone);
        notifyDataSetChanged();
    }

    String selection(int position) { return filtered.get(position).id; }

    @Override public int getCount() { return filtered.size(); }
    @Override public Object getItem(int position) { return filtered.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override public View getView(int position, View existing, ViewGroup parent) {
        Zone zone = filtered.get(position);
        ZoneRow row = existing instanceof ZoneRow ? (ZoneRow) existing : new ZoneRow();
        row.title.setText(zone.city);
        row.summary.setText(context.getString(R.string.settings_zone_result, zone.id, zone.label));
        return row;
    }

    private final class ZoneRow extends LinearLayout {
        final TextView title;
        final TextView summary;

        ZoneRow() {
            super(context);
            setOrientation(VERTICAL);
            widgets.inset(this, 18, 12, 18, 12);
            title = widgets.text("", 16, widgets.ink, true);
            summary = widgets.text("", 13, widgets.muted, false);
            addView(title);
            addView(summary);
        }
    }
}
