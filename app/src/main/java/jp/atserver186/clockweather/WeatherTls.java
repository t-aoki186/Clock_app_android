package jp.atserver186.clockweather;

import android.content.Context;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Arrays;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

/** TLS settings for the two Open-Meteo connections on API 21–25. */
final class WeatherTls {
    private WeatherTls() { }

    static SSLSocketFactory forLegacyAndroid(Context context) throws GeneralSecurityException, IOException {
        KeyStore roots = KeyStore.getInstance(KeyStore.getDefaultType());
        roots.load(null, null);
        CertificateFactory certificates = CertificateFactory.getInstance("X.509");
        try (InputStream x1 = context.getResources().openRawResource(R.raw.weather_isrg_root_x1);
             InputStream x2 = context.getResources().openRawResource(R.raw.weather_isrg_root_x2)) {
            roots.setCertificateEntry("isrg-root-x1", certificates.generateCertificate(x1));
            roots.setCertificateEntry("isrg-root-x2", certificates.generateCertificate(x2));
        }

        X509TrustManager system = trustManager(null);
        X509TrustManager bundled = trustManager(roots);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(null, new TrustManager[] { new ServerTrust(system, bundled) }, null);
        return new Tls12Sockets(tls.getSocketFactory());
    }

    private static X509TrustManager trustManager(KeyStore roots) throws GeneralSecurityException {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init(roots);
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509TrustManager) return (X509TrustManager) manager;
        }
        throw new GeneralSecurityException("No X.509 trust manager");
    }

    private static final class ServerTrust implements X509TrustManager {
        private final X509TrustManager system;
        private final X509TrustManager bundled;

        ServerTrust(X509TrustManager system, X509TrustManager bundled) {
            this.system = system;
            this.bundled = bundled;
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            try {
                system.checkServerTrusted(chain, authType);
            } catch (CertificateException systemError) {
                // Both delegates validate the complete chain. HttpsURLConnection checks the hostname.
                try {
                    bundled.checkServerTrusted(chain, authType);
                } catch (CertificateException bundledError) {
                    // Some old providers wrap the leaf's date error as a generic path error.
                    // This check only refines the diagnostic after both delegates have rejected it.
                    if (chain != null && chain.length > 0) chain[0].checkValidity();
                    throw bundledError;
                }
            }
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            system.checkClientTrusted(chain, authType);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            X509Certificate[] platformRoots = system.getAcceptedIssuers();
            X509Certificate[] bundledRoots = bundled.getAcceptedIssuers();
            X509Certificate[] roots = Arrays.copyOf(platformRoots, platformRoots.length + bundledRoots.length);
            System.arraycopy(bundledRoots, 0, roots, platformRoots.length, bundledRoots.length);
            return roots;
        }
    }

    private static final class Tls12Sockets extends SSLSocketFactory {
        private final SSLSocketFactory delegate;

        Tls12Sockets(SSLSocketFactory delegate) {
            this.delegate = delegate;
        }

        private static Socket tls12(Socket socket) throws IOException {
            SSLSocket ssl = (SSLSocket) socket;
            if (!Arrays.asList(ssl.getSupportedProtocols()).contains("TLSv1.2")) {
                ssl.close();
                throw new SSLException("TLS 1.2 unavailable");
            }
            // Also handle providers that support TLS 1.2 but omit it from enabled defaults.
            ssl.setEnabledProtocols(new String[]{"TLSv1.2"});
            return ssl;
        }

        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket() throws IOException { return tls12(delegate.createSocket()); }
        @Override public Socket createSocket(Socket socket, String host, int port, boolean autoClose) throws IOException {
            return tls12(delegate.createSocket(socket, host, port, autoClose));
        }
        @Override public Socket createSocket(String host, int port) throws IOException {
            return tls12(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
            return tls12(delegate.createSocket(host, port, local, localPort));
        }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException {
            return tls12(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
            return tls12(delegate.createSocket(host, port, local, localPort));
        }
    }
}
