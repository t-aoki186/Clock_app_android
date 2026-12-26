package jp.atserver186.clockweather;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.LinearLayout;
import android.widget.Toast;

import com.google.android.material.checkbox.MaterialCheckBox;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

final class ReleaseDialog {
    private ReleaseDialog() {}

    static Dialog create(SettingsWidgets ui, String current, String latest, Runnable ignore) {
        LinearLayout content = ui.column();
        ui.inset(content, 24, 12, 24, 0);
        content.addView(ui.text(ui.context.getString(R.string.release_message, current, latest),
                16, ui.muted, false));
        MaterialCheckBox check = new MaterialCheckBox(ui.context);
        check.setId(R.id.release_ignore_checkbox);
        check.setText(ui.context.getString(R.string.release_ignore, latest));
        check.setTextColor(ui.ink);
        check.setMinHeight(ui.dp(48));
        check.setOnClickListener(ui::feedback);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = ui.dp(8);
        content.addView(check, params);
        Runnable save = () -> { if (check.isChecked()) ignore.run(); };
        return new MaterialAlertDialogBuilder(ui.context, R.style.ActionDialogTheme)
                .setTitle(R.string.release_title)
                .setView(ui.scroll(content))
                .setPositiveButton(R.string.release_open, (dialog, which) -> {
                    save.run();
                    try {
                        ui.context.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(GitHubReleases.PAGE)));
                    } catch (ActivityNotFoundException | SecurityException unavailable) {
                        Toast.makeText(ui.context, R.string.settings_browser_missing, Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.settings_close, (dialog, which) -> save.run())
                .setOnCancelListener(dialog -> save.run())
                .create();
    }
}
