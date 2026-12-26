package jp.atserver186.clockweather;

import android.util.JsonReader;
import android.util.JsonToken;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import javax.net.ssl.HttpsURLConnection;

final class GitHubReleases {
    private static final String REPOSITORY = "t-aoki186/Clock_app_android";
    private static final String API = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";
    static final String PROJECT = "https://github.com/" + REPOSITORY;
    static final String PAGE = PROJECT + "/releases/latest";

    private GitHubReleases() {}

    static ReleaseVersion latest() throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(API).openConnection();
        try {
            connection.setConnectTimeout(6000);
            connection.setReadTimeout(6000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("User-Agent", "SoraDokei-Android");
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("X-GitHub-Api-Version", "2026-03-10");
            if (connection.getResponseCode() != HttpsURLConnection.HTTP_OK) return null;
            return parse(new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8));
        } finally {
            connection.disconnect();
        }
    }

    // Stream past release notes and assets. Only the tag and publication flags are relevant.
    static ReleaseVersion parse(Reader response) throws IOException {
        try (JsonReader json = new JsonReader(response)) {
            ReleaseVersion version = null;
            json.beginObject();
            while (json.hasNext()) {
                switch (json.nextName()) {
                    case "tag_name":
                        if (json.peek() != JsonToken.STRING) return null;
                        version = ReleaseVersion.parse(json.nextString());
                        break;
                    case "draft":
                    case "prerelease":
                        if (json.nextBoolean()) return null;
                        break;
                    default:
                        json.skipValue();
                }
            }
            json.endObject();
            return json.peek() == JsonToken.END_DOCUMENT ? version : null;
        } catch (IllegalStateException invalidResponse) {
            return null;
        }
    }
}
