package jp.atserver186.clockweather;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class SettingsImages {
    private static final int IMAGE_REQUEST = 7202;
    private final SettingsScreen screen;
    private final BackgroundImages images;
    private String pendingSlot;
    private String previewSlot;
    private Dialog previewDialog;

    SettingsImages(SettingsScreen screen, BackgroundImages images) {
        this.screen = screen;
        this.images = images;
    }

    String pendingSlot() { return pendingSlot; }

    void restorePendingSlot(String slot) {
        if (BackgroundImages.COMMON.equals(slot)) {
            pendingSlot = slot;
            return;
        }
        for (WeatherKind kind : WeatherKind.values()) {
            if (BackgroundImages.slot(kind, true).equals(slot) || BackgroundImages.slot(kind, false).equals(slot)) {
                pendingSlot = slot;
                return;
            }
        }
    }

    String slotSummary(String slot) {
        String source = source(slot);
        if (source == null) return screen.string(R.string.settings_background_default);
        return screen.string(source.equals(slot) ? R.string.settings_background_custom : R.string.settings_background_inherit);
    }

    private String source(String slot) {
        if (images.has(slot)) return slot;
        return images.has(BackgroundImages.COMMON) ? BackgroundImages.COMMON : null;
    }

    private String slotTitle(String slot) {
        if (BackgroundImages.COMMON.equals(slot)) return screen.string(R.string.settings_background_common);
        for (WeatherKind kind : WeatherKind.values()) {
            if (BackgroundImages.slot(kind, true).equals(slot)) {
                return screen.string(R.string.settings_background_day, screen.string(kind.labelRes()));
            }
            if (BackgroundImages.slot(kind, false).equals(slot)) {
                return screen.string(R.string.settings_background_night, screen.string(kind.labelRes()));
            }
        }
        return screen.string(R.string.settings_background);
    }

    void showSlots() {
        SettingsWidgets ui = screen.widgets();
        LinearLayout content = ui.column();
        LinearLayout choices = ui.column();
        for (WeatherKind kind : WeatherKind.values()) {
            for (boolean daylight : new boolean[]{true, false}) {
                String target = BackgroundImages.slot(kind, daylight);
                screen.addRow(choices, ui.actionRow(slotTitle(target), slotSummary(target), () -> showSlot(target)));
            }
        }
        ScrollView scroll = ui.scroll(choices);
        content.addView(scroll, new LinearLayout.LayoutParams(-1, ui.listHeight()));
        screen.appendDialogButton(content, R.string.settings_close, false, screen::dismissDialog);
        screen.showDialog(screen.string(R.string.settings_background_variants), content);
    }

    void showSlot(String slot) {
        SettingsWidgets ui = screen.widgets();
        String source = source(slot);
        String summary = slotSummary(slot);
        LinearLayout content = ui.column();
        FrameLayout preview = new FrameLayout(screen.activity());
        BackgroundPalette palette = palette(slot);
        GradientDrawable gradient = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{palette.top, palette.middle, palette.horizon});
        gradient.setCornerRadius(ui.dp(20));
        preview.setBackground(gradient);
        preview.setClipToOutline(true);
        ImageView image = new ImageView(screen.activity());
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setContentDescription(screen.string(R.string.settings_background_preview));
        preview.addView(image, new FrameLayout.LayoutParams(-1, -1));
        View dim = new View(screen.activity());
        dim.setBackgroundColor(Color.argb((100 - screen.settings().brightness()) * 255 / 100, 0, 0, 0));
        dim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        preview.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        int height = screen.activity().getResources().getConfiguration().screenHeightDp;
        content.addView(preview, new LinearLayout.LayoutParams(-1, ui.dp(Math.min(200, Math.max(72, (height - 210) / 2)))));
        TextView status = ui.text(summary, 14, ui.muted, false);
        ui.inset(status, 4, 10, 4, 6);
        content.addView(status);
        screen.appendDialogButton(content, R.string.settings_background_image_pick, true, () -> pick(slot));
        if (images.has(slot)) {
            screen.appendDialogButton(content, R.string.settings_background_remove, false, () -> reset(slot));
        }
        screen.appendDialogButton(content, BackgroundImages.COMMON.equals(slot) ? R.string.settings_close : R.string.settings_back_to_variants,
                false, BackgroundImages.COMMON.equals(slot) ? screen::dismissDialog : this::showSlots);
        Dialog owner = screen.showDialog(slotTitle(slot), content);
        previewDialog = owner;
        previewSlot = slot;
        owner.setOnDismissListener(ignored -> {
            image.setImageDrawable(null);
            if (previewDialog == owner) {
                previewDialog = null;
                previewSlot = null;
            }
        });
        if (source != null) images.load(source, bitmap -> {
            if (!screen.isActive(owner)) return;
            if (bitmap != null) image.setImageBitmap(bitmap);
            else status.setText(R.string.settings_background_unreadable);
        });
    }

    private BackgroundPalette palette(String slot) {
        for (WeatherKind kind : WeatherKind.values()) {
            if (BackgroundImages.slot(kind, true).equals(slot)) return BackgroundPalette.forWeather(kind, true);
            if (BackgroundImages.slot(kind, false).equals(slot)) return BackgroundPalette.forWeather(kind, false);
        }
        return BackgroundPalette.forWeather(WeatherKind.UNKNOWN, true);
    }

    private void pick(String slot) {
        Intent chooser = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        chooser.setType("image/*");
        chooser.addCategory(Intent.CATEGORY_OPENABLE);
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        pendingSlot = slot;
        try {
            screen.activity().startActivityForResult(chooser, IMAGE_REQUEST);
        } catch (ActivityNotFoundException missing) {
            chooser.setAction(Intent.ACTION_GET_CONTENT);
            try {
                screen.activity().startActivityForResult(chooser, IMAGE_REQUEST);
            } catch (ActivityNotFoundException unavailable) {
                pendingSlot = null;
                screen.toast(R.string.settings_background_picker_failure);
            }
        }
    }

    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != IMAGE_REQUEST) return false;
        String slot = pendingSlot;
        pendingSlot = null;
        Uri uri = data == null ? null : data.getData();
        if (slot != null && resultCode == Activity.RESULT_OK && uri != null) {
            Dialog owner = slot.equals(previewSlot) ? previewDialog : null;
            images.save(slot, uri, success -> {
                if (!success) {
                    if (!screen.isDisposed()) screen.toast(R.string.settings_background_save_failed);
                    return;
                }
                screen.changed(true);
                if (!screen.isDisposed() && (owner == null || screen.isActive(owner))) showSlot(slot);
            });
        }
        return true;
    }

    private void reset(String slot) {
        Dialog owner = previewDialog;
        images.reset(slot, success -> {
            if (!success) {
                if (!screen.isDisposed()) screen.toast(R.string.settings_background_reset_failed);
                return;
            }
            screen.changed(true);
            if (screen.isActive(owner)) showSlot(slot);
        });
    }

    void confirmResetAll() {
        SettingsWidgets ui = screen.widgets();
        LinearLayout content = ui.column();
        content.addView(ui.text(screen.string(R.string.settings_background_reset_message), 15, ui.muted, false));
        screen.appendDialogButton(content, R.string.settings_background_reset_button, true, () -> {
            screen.dismissDialog();
            images.resetAll(success -> {
                if (success) {
                    screen.settings().resetBackgroundPreferences();
                    screen.changed(true);
                } else if (!screen.isDisposed()) {
                    screen.toast(R.string.settings_background_reset_failed);
                }
            });
        });
        screen.appendDialogButton(content, R.string.settings_cancel, false, screen::dismissDialog);
        screen.showDialog(screen.string(R.string.settings_background_reset_all), content);
    }
}
