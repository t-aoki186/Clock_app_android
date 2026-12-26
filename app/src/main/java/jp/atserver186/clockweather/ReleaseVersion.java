package jp.atserver186.clockweather;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stable release tags and Android version names use the same numeric components. */
final class ReleaseVersion implements Comparable<ReleaseVersion> {
    private static final Pattern STABLE = Pattern.compile(
            "[vV]?([0-9]{1,9})\\.([0-9]{1,9})(?:\\.([0-9]{1,9}))?(?:\\+[A-Za-z0-9.-]+)?");
    private final int major, minor, patch;

    private ReleaseVersion(int major, int minor, int patch) {
        this.major = major;
        this.minor = minor;
        this.patch = patch;
    }

    static ReleaseVersion parse(String value) {
        if (value == null) return null;
        Matcher match = STABLE.matcher(value.trim());
        if (!match.matches()) return null;
        return new ReleaseVersion(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
                match.group(3) == null ? 0 : Integer.parseInt(match.group(3)));
    }

    @Override public int compareTo(ReleaseVersion other) {
        if (major != other.major) return Integer.compare(major, other.major);
        if (minor != other.minor) return Integer.compare(minor, other.minor);
        return Integer.compare(patch, other.patch);
    }

    @Override public String toString() { return major + "." + minor + "." + patch; }
}
