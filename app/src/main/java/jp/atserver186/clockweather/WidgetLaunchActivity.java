package jp.atserver186.clockweather;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Resolve the current choice at tap time, even if the launcher cached an older widget. */
public final class WidgetLaunchActivity extends Activity {
    static final class Entry {
        final String packageName;
        final String label;

        Entry(String packageName, String label) {
            this.packageName = packageName;
            this.label = label;
        }
    }

    static String label(Context context, String name) {
        if (name.isEmpty()) return context.getString(R.string.widget_app_default);
        PackageManager manager = context.getPackageManager();
        try {
            return manager.getApplicationLabel(manager.getApplicationInfo(name, 0)).toString();
        } catch (PackageManager.NameNotFoundException missing) {
            return context.getString(R.string.widget_app_default);
        }
    }

    static List<Entry> apps(Context context) {
        PackageManager manager = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        seen.add(context.getPackageName());
        for (ResolveInfo item : manager.queryIntentActivities(launcher, 0)) {
            if (Thread.currentThread().isInterrupted()) break;
            String name = item.activityInfo.packageName;
            if (item.activityInfo.exported && seen.add(name)) {
                entries.add(new Entry(name, manager.getApplicationLabel(item.activityInfo.applicationInfo).toString()));
            }
        }
        Collator order = Collator.getInstance();
        java.util.Collections.sort(entries, (a, b) -> order.compare(a.label, b.label));
        entries.add(0, new Entry("", context.getString(R.string.widget_app_default)));
        return entries;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String name = new SettingsStore(this).widgetApp();
        try {
            if (!name.isEmpty()) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(name);
                if (launch != null) {
                    try {
                        startActivity(launch);
                        return;
                    } catch (ActivityNotFoundException | SecurityException unavailable) {
                        // The chosen application may have been disabled or removed since selection.
                    }
                }
                Toast.makeText(this, R.string.widget_app_missing, Toast.LENGTH_SHORT).show();
            }
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP));
        } finally {
            finish();
        }
    }
}
