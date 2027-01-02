package jp.atserver186.clockweather;

/** The percentage always belongs to the clock, including in a vertical stack. */
enum PanelRatio {
    APP("app_clock_percent"),
    WIDGET("widget_clock_percent"),
    SAVER("saver_clock_percent");

    static final int MIN = 30;
    static final int MAX = 70;
    static final int STEP = 5;
    static final int DEFAULT = 55;
    final String key;

    PanelRatio(String key) {
        this.key = key;
    }

    static int normalize(int value) {
        int bounded = Math.max(MIN, Math.min(MAX, value));
        return Math.round((float) bounded / STEP) * STEP;
    }
}
