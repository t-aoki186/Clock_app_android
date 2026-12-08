package jp.atserver186.clockweather;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertificateExpiredException;
import java.security.cert.CertificateNotYetValidException;

import javax.net.ssl.SSLHandshakeException;
import javax.net.ssl.SSLPeerUnverifiedException;

final class WeatherTlsChecks {
    private WeatherTlsChecks() { }

    static void run() throws Exception {
        require("forecast".equals(WeatherHttp.endpoint(new URL("https://api.open-meteo.com/v1/forecast?latitude=35"))),
                "forecast endpoint");
        require("geocoding".equals(WeatherHttp.endpoint(new URL("https://geocoding-api.open-meteo.com:443/v1/search"))),
                "geocoding endpoint");
        require(WeatherHttp.endpoint(new URL("http://api.open-meteo.com/v1/forecast")) == null,
                "HTTPS required");
        require(WeatherHttp.endpoint(new URL("https://api.open-meteo.com.example.org/")) == null,
                "actual hostname must match");
        require(WeatherHttp.endpoint(new URL("https://example.org@api.open-meteo.com/")) == null,
                "reject endpoint with credentials");
        require(WeatherHttp.endpoint(new URL("https://api.open-meteo.com:444/")) == null,
                "reject arbitrary endpoint port");

        requireCategory("dns", new IOException("wrapped", new UnknownHostException("ignored")));
        requireCategory("timeout", new IOException("wrapped", new SocketTimeoutException("ignored")));
        requireCategory("peer-identity", new SSLPeerUnverifiedException("ignored"));
        requireCategory("certificate-expired", handshake(new CertificateExpiredException("ignored")));
        requireCategory("certificate-not-yet-valid", handshake(new CertificateNotYetValidException("ignored")));
        requireCategory("certificate-chain", handshake(new CertPathValidatorException("ignored")));
        requireCategory("tls-handshake", new SSLHandshakeException("ignored"));
        requireCategory("http-429", new WeatherHttp.RateLimitException("60"));
    }

    private static IOException handshake(Throwable cause) {
        SSLHandshakeException error = new SSLHandshakeException("ignored");
        error.initCause(cause);
        return error;
    }

    private static void requireCategory(String expected, IOException error) {
        require(expected.equals(WeatherHttp.failureCategory(error)), "weather failure category " + expected);
    }

    private static void require(boolean condition, String check) {
        if (!condition) throw new AssertionError(check);
    }
}
