package jp.atserver186.clockweather;

public enum WeatherKind {
    CLEAR(R.string.weather_clear, 0),
    CLOUD(R.string.weather_cloud, 3),
    RAIN(R.string.weather_rain, 61),
    SNOW(R.string.weather_snow, 71),
    FOG(R.string.weather_fog, 45),
    THUNDER(R.string.weather_thunder, 95),
    UNKNOWN(R.string.weather_unknown, -1);

    private final int label;
    final int exampleCode;

    WeatherKind(int label, int exampleCode) {
        this.label = label;
        this.exampleCode = exampleCode;
    }

    public int labelRes() { return label; }

    public static WeatherKind fromWmo(int code) {
        switch (code) {
            case 0: case 1:
                return CLEAR;
            case 2: case 3:
                return CLOUD;
            case 45: case 48:
                return FOG;
            case 51: case 53: case 55: case 56: case 57:
            case 61: case 63: case 65: case 66: case 67: case 80: case 81: case 82:
                return RAIN;
            case 71: case 73: case 75: case 77: case 85: case 86:
                return SNOW;
            case 95: case 96: case 99:
                return THUNDER;
            default:
                return UNKNOWN;
        }
    }
}
