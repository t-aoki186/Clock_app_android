package jp.atserver186.clockweather;

import android.app.Activity;
import android.app.Dialog;
import android.app.Instrumentation;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.PatternMatcher;
import android.view.View;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.checkbox.MaterialCheckBox;

import java.io.IOException;
import java.io.StringReader;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

final class ReleaseChecks {
    private static void require(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }

    static void run(Context context) throws Exception {
        ReleaseVersion latest = GitHubReleases.parse(new StringReader(
                "{\"assets\":[{\"tag_name\":\"ignored\"}],\"tag_name\":\"v1.10.0\",\"prerelease\":false,\"draft\":false}"));
        require(latest != null && latest.toString().equals("1.10.0"), "release tag");
        require(latest.compareTo(ReleaseVersion.parse("1.9.99")) > 0, "numeric minor comparison");
        require(latest.compareTo(ReleaseVersion.parse("1.10.1")) < 0, "newer installed patch");
        require(latest.compareTo(ReleaseVersion.parse("V1.10+build.2")) == 0, "equivalent names");
        require(ReleaseVersion.parse("1.11.0-rc1") == null && ReleaseVersion.parse("v999999999999.3.0") == null,
                "unsupported version tags");
        for (String flag : new String[]{"draft", "prerelease"}) {
            require(GitHubReleases.parse(new StringReader("{\"tag_name\":\"v9.0.0\",\"" + flag + "\":true}")) == null,
                    "skip " + flag);
        }
        require(GitHubReleases.parse(new StringReader("{\"message\":\"Not Found\"}")) == null, "missing tag");
        SharedPreferences prefs = context.getSharedPreferences("release-check-test", Context.MODE_PRIVATE);
        prefs.edit().clear().commit();
        try {
            long now = 1_800_000_000_000L;
            ReleaseChecker check = new ReleaseChecker(prefs, "1.9.0");
            ReleaseChecker.Source noRequest = () -> { throw new AssertionError("unexpected network call"); };
            require(check.check(now, () -> { throw new IOException("offline"); }) == null, "offline");
            require(check.check(now + 1000, noRequest) == null, "failure backoff");
            now += TimeUnit.MINUTES.toMillis(15);
            require("1.10.0".equals(check.check(now, () -> latest)), "new release");
            require("1.10.0".equals(check.check(now + 1, noRequest)), "cache");
            require(new ReleaseChecker(prefs, "1.10.0").check(now, noRequest) == null, "current build");
            require(new ReleaseChecker(prefs, "2.0.0").check(now, noRequest) == null, "no downgrade");
            check.ignore("1.10.0");
            check = new ReleaseChecker(prefs, "1.9.0");
            require(check.check(now, noRequest) == null, "remember ignored version");
            now += TimeUnit.HOURS.toMillis(6);
            require("1.10.1".equals(check.check(now, () -> ReleaseVersion.parse("v1.10.1"))), "next release");
        } finally { prefs.edit().clear().commit(); }
    }

    static void dialogs(Instrumentation test, Activity activity, boolean capture) throws Throwable {
        IntentFilter filter = new IntentFilter(Intent.ACTION_VIEW);
        filter.addDataScheme("https");
        filter.addDataAuthority("github.com", null);
        filter.addDataPath("/t-aoki186/Clock_app_android/releases/latest", PatternMatcher.PATTERN_LITERAL);
        Instrumentation.ActivityMonitor browser = test.addMonitor(filter, null, true);
        try {
            for (boolean dark : new boolean[]{false, true}) {
                AtomicReference<Dialog> dialog = new AtomicReference<>();
                boolean[] ignored = {false};
                AppearanceChecks.checkUi(test, () -> {
                    SettingsWidgets ui = new SettingsWidgets(activity, dark);
                    dialog.set(ReleaseDialog.create(ui, "1.4.0", "1.5.0", () -> ignored[0] = true));
                    ui.show(dialog.get());
                });
                View decor = dialog.get().getWindow().getDecorView();
                AppearanceChecks.frame(test, decor);
                AppearanceChecks.checkUi(test, () -> {
                    MaterialCheckBox box = decor.findViewById(R.id.release_ignore_checkbox);
                    require(box.isShown() && !box.isChecked(), "visible unchecked option");
                    if (capture) AppearanceChecks.saveView(activity, decor, dark ? "release-dark" : "release-light");
                    if (dark) box.performClick();
                    ((AlertDialog) dialog.get()).getButton(dark ? DialogInterface.BUTTON_POSITIVE
                            : DialogInterface.BUTTON_NEGATIVE).performClick();
                });
                test.waitForIdleSync();
                require(!dialog.get().isShowing() && ignored[0] == dark, "dismiss and remember checkbox");
                require(browser.getHits() == (dark ? 1 : 0), "latest page intent only on open");
            }
        } finally { test.removeMonitor(browser); }
    }
}
