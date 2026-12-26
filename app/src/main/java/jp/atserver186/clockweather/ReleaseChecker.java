package jp.atserver186.clockweather;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class ReleaseChecker {
    interface Source { ReleaseVersion latest() throws IOException; }
    interface Listener { void available(String version); }

    private static final Executor WORKER = Executors.newSingleThreadExecutor();
    private static final long FRESH_MS = TimeUnit.HOURS.toMillis(6);
    private static final long RETRY_MS = TimeUnit.MINUTES.toMillis(15);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SharedPreferences preferences;
    private final ReleaseVersion installed;
    private Listener listener;
    private boolean checking;

    ReleaseChecker(Context context) {
        this(context.getSharedPreferences("releases", Context.MODE_PRIVATE), installedName(context));
    }

    ReleaseChecker(SharedPreferences preferences, String versionName) {
        this.preferences = preferences;
        installed = ReleaseVersion.parse(versionName);
    }

    static String installedName(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException missing) {
            return "";
        }
    }

    void start(Listener listener) {
        this.listener = listener;
        if (checking || installed == null) return;
        checking = true;
        WORKER.execute(() -> {
            String latest = check(System.currentTimeMillis(), GitHubReleases::latest);
            main.post(() -> {
                checking = false;
                if (this.listener != null && latest != null) this.listener.available(latest);
            });
        });
    }

    void stop() { listener = null; }

    void ignore(String version) {
        preferences.edit().putString("ignored", version).apply();
    }

    String check(long now, Source source) {
        if (installed == null) return null;
        ReleaseVersion latest = ReleaseVersion.parse(preferences.getString("latest", null));
        long age = now - preferences.getLong("checked_at", 0);
        if (age < 0 || age >= (latest == null ? RETRY_MS : FRESH_MS) || !preferences.contains("checked_at")) {
            try {
                latest = source.latest();
            } catch (IOException | SecurityException unavailable) {
                latest = null;
            }
            preferences.edit().putLong("checked_at", now)
                    .putString("latest", latest == null ? null : latest.toString()).apply();
        }
        if (latest == null || latest.compareTo(installed) <= 0) return null;
        String version = latest.toString();
        return version.equals(preferences.getString("ignored", null)) ? null : version;
    }
}
