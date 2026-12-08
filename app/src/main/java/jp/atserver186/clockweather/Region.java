package jp.atserver186.clockweather;

public final class Region {
    public static final Region DEFAULT = new Region("東京", 35.6895, 139.6917, "Asia/Tokyo");

    public final String name;
    public final double latitude;
    public final double longitude;
    public final String zoneId;
    public final String detail;

    public Region(String name, double latitude, double longitude, String zoneId) {
        this(name, latitude, longitude, zoneId, "");
    }

    Region(String name, double latitude, double longitude, String zoneId, String detail) {
        if (name == null || name.trim().isEmpty()
                || !(latitude >= -90 && latitude <= 90 && longitude >= -180 && longitude <= 180)) {
            throw new IllegalArgumentException("Invalid region");
        }
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
        this.zoneId = zoneId == null || zoneId.isEmpty() ? null : zoneId;
        this.detail = detail;
    }

    String cacheKey() {
        return latitude + "," + longitude;
    }
}
