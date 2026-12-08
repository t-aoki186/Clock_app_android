package jp.atserver186.clockweather;

import android.content.Context;
import android.os.Build;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.net.UnknownServiceException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLPeerUnverifiedException;
import javax.net.ssl.SSLSocketFactory;

final class WeatherHttp {
    private static final String TAG = "WeatherHttp";
    private static final int MAX_RESPONSE_CHARS = 128 * 1024;
    private final Context context;
    private SSLSocketFactory legacyFactory;

    WeatherHttp(Context context) {
        this.context = context.getApplicationContext();
    }

    String get(String address) throws IOException {
        URL url = new URL(address);
        String endpoint = endpoint(url);
        if (endpoint == null) throw new IOException("Unsupported weather endpoint");

        SSLSocketFactory factory = null;
        if (Build.VERSION.SDK_INT <= 25) {
            try {
                factory = legacyFactory();
            } catch (GeneralSecurityException | IOException error) {
                Log.w(TAG, endpoint + ": tls-setup (API " + Build.VERSION.SDK_INT + ")");
                throw new IOException("Legacy TLS setup failed", error);
            }
        }
        try {
            return read(url, factory);
        } catch (IOException error) {
            // Do not log exception messages or URL query strings, which include locations.
            Log.w(TAG, endpoint + ": " + failureCategory(error) + " (API " + Build.VERSION.SDK_INT + ")");
            throw error;
        }
    }

    private static String read(URL url, SSLSocketFactory socketFactory) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        if (socketFactory != null) connection.setSSLSocketFactory(socketFactory);
        try {
            int status = connection.getResponseCode();
            if (status == 429) throw new RateLimitException(connection.getHeaderField("Retry-After"));
            if (status != HttpsURLConnection.HTTP_OK) throw new HttpStatusException(status);
            try (InputStreamReader reader = new InputStreamReader(
                    connection.getInputStream(), StandardCharsets.UTF_8)) {
                char[] buffer = new char[2048];
                StringBuilder response = new StringBuilder();
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    if (response.length() + count > MAX_RESPONSE_CHARS) {
                        throw new IOException("Weather response too large");
                    }
                    response.append(buffer, 0, count);
                }
                return response.toString();
            }
        } finally {
            connection.disconnect();
        }
    }

    static JSONObject parseObject(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.optBoolean("error")) throw new JSONException("Open-Meteo returned an error");
        return root;
    }

    static String endpoint(URL url) {
        if (!"https".equals(url.getProtocol()) || url.getUserInfo() != null
                || (url.getPort() != -1 && url.getPort() != 443)) return null;
        if ("api.open-meteo.com".equals(url.getHost())) return "forecast";
        return "geocoding-api.open-meteo.com".equals(url.getHost()) ? "geocoding" : null;
    }

    static String failureCategory(IOException error) {
        if (error instanceof RateLimitException) return "http-429";
        if (error instanceof HttpStatusException) return "http-" + ((HttpStatusException) error).status;
        boolean certificate = false;
        boolean tls = false;
        Throwable cause = error;
        for (int depth = 0; depth < 16 && cause != null; depth++, cause = cause.getCause()) {
            if (cause instanceof CertificateNotYetValidException) return "certificate-not-yet-valid";
            if (cause instanceof CertificateExpiredException) return "certificate-expired";
            if (cause instanceof SSLPeerUnverifiedException) return "peer-identity";
            if (cause instanceof UnknownHostException) return "dns";
            if (cause instanceof SocketTimeoutException) return "timeout";
            if (cause instanceof ConnectException || cause instanceof NoRouteToHostException) return "connect";
            certificate |= cause instanceof CertificateException || cause instanceof CertPathValidatorException;
            tls |= cause instanceof SSLException || cause instanceof UnknownServiceException;
        }
        if (certificate) return "certificate-chain";
        return tls ? "tls-handshake" : "network-io";
    }

    private synchronized SSLSocketFactory legacyFactory() throws GeneralSecurityException, IOException {
        if (legacyFactory == null) legacyFactory = WeatherTls.forLegacyAndroid(context);
        return legacyFactory;
    }

    private static final class HttpStatusException extends IOException {
        private static final long serialVersionUID = 1L;
        final int status;

        HttpStatusException(int status) {
            super("HTTP " + status);
            this.status = status;
        }
    }

    static final class RateLimitException extends IOException {
        private static final long serialVersionUID = 1L;
        final long retryAfterMillis;

        RateLimitException(String value) {
            super("HTTP 429");
            long seconds = 900;
            if (value != null) {
                try {
                    seconds = Long.parseLong(value);
                } catch (NumberFormatException ignored) {
                    // The default backoff also covers a missing or date-form Retry-After.
                }
            }
            retryAfterMillis = Math.max(60, Math.min(86_400, seconds)) * 1000;
        }
    }
}
