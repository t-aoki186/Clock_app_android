package jp.atserver186.clockweather;

import android.content.pm.ActivityInfo;
import android.service.dreams.DreamService;
import android.view.ContextThemeWrapper;
import android.view.Window;
import android.view.WindowManager;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public final class ClockDreamService extends DreamService {
    private ScreenSaverView scene;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);
        SettingsStore settings = new SettingsStore(this);
        Window window = getWindow();
        WindowManager.LayoutParams params = window.getAttributes();
        params.screenOrientation = settings.saverPortrait()
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        window.setAttributes(params);
        scene = new ScreenSaverView(new ContextThemeWrapper(window.getContext(), R.style.AppTheme));
        setContentView(scene);
        WindowInsetsControllerCompat bars = WindowCompat.getInsetsController(window, scene);
        bars.setSystemBarsBehavior(WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(WindowInsetsCompat.Type.systemBars());
    }

    @Override public void onDreamingStarted() {
        super.onDreamingStarted();
        if (scene != null) scene.start();
    }

    @Override public void onDreamingStopped() {
        if (scene != null) scene.stop();
        super.onDreamingStopped();
    }

    @Override public void onDetachedFromWindow() {
        if (scene != null) {
            scene.release();
            scene = null;
        }
        super.onDetachedFromWindow();
    }
}
