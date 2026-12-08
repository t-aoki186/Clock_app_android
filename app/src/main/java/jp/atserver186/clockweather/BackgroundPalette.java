package jp.atserver186.clockweather;

final class BackgroundPalette {
    final int top;
    final int middle;
    final int horizon;
    final int glow;

    private BackgroundPalette(int top, int middle, int horizon, int glow) {
        this.top = top;
        this.middle = middle;
        this.horizon = horizon;
        this.glow = glow;
    }

    static BackgroundPalette forWeather(WeatherKind kind, boolean day) {
        switch (kind) {
            case CLEAR:
                return day
                        ? sky(0x183065, 0x296BB1, 0x638DA9, 0x749CCC)
                        : sky(0x0A1129, 0x162951, 0x3B3864, 0x6762B1);
            case CLOUD:
                return day
                        ? sky(0x465267, 0x6E7C91, 0x8D9AAD, 0xCFCDD7)
                        : sky(0x101521, 0x282F42, 0x495064, 0x6B738A);
            case RAIN:
                return day
                        ? sky(0x2B3A4E, 0x4C6379, 0x72869C, 0xA2B4C3)
                        : sky(0x0D1626, 0x1C3046, 0x3A4D63, 0x677D99);
            case SNOW:
                return day
                        ? sky(0x394C68, 0x6B8198, 0x91A6BA, 0xCCDCEB)
                        : sky(0x101B37, 0x273D61, 0x4A5976, 0x8C9ABF);
            case FOG:
                return day
                        ? sky(0x4D596D, 0x728190, 0x94A4B0, 0xD8E0E0)
                        : sky(0x151D2B, 0x2E394D, 0x515968, 0x788291);
            case THUNDER:
                return day
                        ? sky(0x262941, 0x3D445C, 0x61677D, 0x8880A8)
                        : sky(0x100F24, 0x262442, 0x463C61, 0x7565A4);
            case UNKNOWN:
            default:
                return day
                        ? sky(0x292742, 0x47577F, 0x66799B, 0x9D9BC7)
                        : sky(0x11132A, 0x232748, 0x433C64, 0x756FA7);
        }
    }

    private static BackgroundPalette sky(int top, int middle, int horizon, int glow) {
        return new BackgroundPalette(0xFF000000 | top, 0xFF000000 | middle,
                0xFF000000 | horizon, glow);
    }
}
