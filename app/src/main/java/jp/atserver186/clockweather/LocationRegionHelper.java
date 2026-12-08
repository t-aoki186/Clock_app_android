package jp.atserver186.clockweather;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

final class LocationRegionHelper {
    private static final long MAX_AGE_NANOS = TimeUnit.MINUTES.toNanos(15);
    private static final long TIMEOUT_MILLIS = TimeUnit.SECONDS.toMillis(25);

    interface Listener {
        void finished(Location location);
    }

    private final Context context;
    private final LocationManager manager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finish(null);
    private final LocationListener locationListener = new LocationListener() {
        @Override public void onLocationChanged(Location location) { finish(location); }
        @Override public void onStatusChanged(String provider, int status, Bundle extras) { }
        @Override public void onProviderEnabled(String provider) { }
        @Override public void onProviderDisabled(String provider) { }
    };

    private Listener listener;

    LocationRegionHelper(Context context) {
        this.context = context;
        manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
    }

    boolean hasPermission() {
        return has(Manifest.permission.ACCESS_COARSE_LOCATION) || has(Manifest.permission.ACCESS_FINE_LOCATION);
    }

    @SuppressLint("MissingPermission")
    void locate(Listener callback) {
        cancel();
        listener = callback;
        if (manager == null || !hasPermission()) {
            finish(null);
            return;
        }

        List<String> providers = new ArrayList<>();
        List<String> enabled = manager.getProviders(true);
        if (has(Manifest.permission.ACCESS_FINE_LOCATION) && enabled.contains(LocationManager.GPS_PROVIDER)) {
            providers.add(LocationManager.GPS_PROVIDER);
        }
        if (enabled.contains(LocationManager.NETWORK_PROVIDER)) providers.add(LocationManager.NETWORK_PROVIDER);
        if (enabled.contains(LocationManager.PASSIVE_PROVIDER)) providers.add(LocationManager.PASSIVE_PROVIDER);

        Location recent = null;
        for (String provider : providers) {
            try {
                Location candidate = manager.getLastKnownLocation(provider);
                if (candidate != null && SystemClock.elapsedRealtimeNanos() - candidate.getElapsedRealtimeNanos() < MAX_AGE_NANOS
                        && (recent == null || candidate.getElapsedRealtimeNanos() > recent.getElapsedRealtimeNanos())) {
                    recent = candidate;
                }
            } catch (IllegalArgumentException | SecurityException unavailable) {
                // Provider can be disabled or permission revoked while Settings is open.
            }
        }
        if (recent != null) {
            finish(recent);
            return;
        }

        boolean requested = false;
        for (String provider : providers) {
            if (LocationManager.PASSIVE_PROVIDER.equals(provider) && providers.size() > 1) continue;
            try {
                manager.requestLocationUpdates(provider, 0L, 0f, locationListener, Looper.getMainLooper());
                requested = true;
            } catch (IllegalArgumentException | SecurityException unavailable) {
                // Continue with another enabled provider if present.
            }
        }
        if (requested) handler.postDelayed(timeout, TIMEOUT_MILLIS);
        else finish(null);
    }

    @SuppressLint("MissingPermission")
    void cancel() {
        listener = null;
        handler.removeCallbacks(timeout);
        if (manager != null) {
            try {
                manager.removeUpdates(locationListener);
            } catch (SecurityException ignored) {
                // Revoked permission also stops access to provider updates.
            }
        }
    }

    private boolean has(String permission) {
        return context.checkCallingOrSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void finish(Location location) {
        Listener callback = listener;
        cancel();
        if (callback != null) callback.finished(location);
    }
}
