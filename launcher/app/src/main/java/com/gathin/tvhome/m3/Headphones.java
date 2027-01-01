package com.gathin.tvhome.m3;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.ParcelUuid;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;

/**
 * The headphones and speakers paired with the TV, for quick settings: which one is connected, and connecting or
 * disconnecting one, of any make. Only while the panel is open, and without scanning. Connecting isn't in Android's public
 * documentation, but the audio profile's call for it is open to apps with Bluetooth access (read in the source of
 * Android 9 and 11 to 15). It says no to a device without the A2DP sound profile, which paired() leaves out, and to one
 * marked not to connect: some TVs, TCL's for one, do that on their own Disconnect until their own Connect is pressed.
 */
@SuppressLint("MissingPermission")                      // allowed() is asked first, and a refusal is caught
final class Headphones {
    /** How long connecting may take (1 to 5 s on a TCL), and how long "not found" then stays. */
    static final long WAIT = 12_000, TOLD = 6_000;

    private static final UUID SINK = UUID.fromString("0000110B-0000-1000-8000-00805F9B34FB");

    private final Context app;
    private final BluetoothAdapter adapter;
    private BluetoothProfile audio;                     // null until Android hands it over
    private List<BluetoothDevice> paired = new ArrayList<>();
    private BluetoothDevice asked;
    private boolean wantOn, closed;
    private long askedAt;

    Headphones(Context c) {
        app = c.getApplicationContext();
        BluetoothManager m = app.getSystemService(BluetoothManager.class);
        adapter = m == null ? null : m.getAdapter();
    }

    static boolean possible(Context c) { return c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH); }

    /** Android 12 and newer ask the person first. */
    boolean allowed() {
        return Build.VERSION.SDK_INT < 31 || app.checkSelfPermission(M3Home.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    /** ready runs on the main thread once the headphones can be read and connected. */
    void start(Runnable ready) {
        if (adapter == null || audio != null || !allowed()) return;
        try {
            paired = new ArrayList<>();
            for (BluetoothDevice d : adapter.getBondedDevices()) if (plays(d)) paired.add(d);
            adapter.getProfileProxy(app, new BluetoothProfile.ServiceListener() {
                @Override public void onServiceConnected(int profile, BluetoothProfile proxy) {
                    if (closed) { adapter.closeProfileProxy(profile, proxy); return; }
                    audio = proxy;
                    paired.sort(Comparator.comparing(d -> !connected(d)));   // the connected one first
                    // The TV lost power meanwhile, say: the sound is still on headphones that are gone.
                    if (connected() == null) HeadphonesSound.stranded(app);
                    ready.run();
                }

                @Override public void onServiceDisconnected(int profile) { audio = null; }
            }, BluetoothProfile.A2DP);
        } catch (SecurityException e) {
            paired = new ArrayList<>();
        }
    }

    void close() {
        closed = true;
        if (audio != null) adapter.closeProfileProxy(BluetoothProfile.A2DP, audio);
        audio = null;
    }

    /** Whether it takes sound over A2DP, the same question Android asks before it connects one. */
    private static boolean plays(BluetoothDevice d) {
        ParcelUuid[] can = d.getUuids();                // null when the TV never learned what it can do
        if (can != null) for (ParcelUuid u : can) if (SINK.equals(u.getUuid())) return true;
        return false;
    }

    /** Empty too while Bluetooth is off, or before Android has answered. */
    List<BluetoothDevice> paired() { return audio == null ? new ArrayList<>() : paired; }

    /** As the TV's own Bluetooth page names them. */
    String name(BluetoothDevice d) {
        String s = null;
        try {
            s = Build.VERSION.SDK_INT >= 30 ? d.getAlias() : d.getName();
        } catch (SecurityException e) {
            // the permission was taken back meanwhile
        }
        return s == null || s.trim().isEmpty() ? "Headphones" : s;
    }

    private int state(BluetoothDevice d) {
        try {
            return audio == null ? BluetoothProfile.STATE_DISCONNECTED : audio.getConnectionState(d);
        } catch (SecurityException e) {
            return BluetoothProfile.STATE_DISCONNECTED;
        }
    }

    boolean connected(BluetoothDevice d) { return state(d) == BluetoothProfile.STATE_CONNECTED; }

    /** The one playing, or null. */
    BluetoothDevice connected() {
        for (BluetoothDevice d : paired()) if (connected(d)) return d;
        return null;
    }

    /** What the quick settings button says. */
    String status() {
        if (!allowed()) return "Connect yours";
        List<BluetoothDevice> all = paired();
        if (all.isEmpty()) return adapter != null && adapter.isEnabled() ? "None paired" : "Bluetooth is off";
        String news = asked == null ? null : news(asked);
        if (news != null) return news;
        return connected() != null ? "Connected" : all.size() == 1 ? "Not connected" : "Choose";
    }

    /** What one of several says under its name. */
    String status(BluetoothDevice d) {
        String news = d.equals(asked) ? news(d) : null;
        return news != null ? news : connected(d) ? "Connected" : "Not connected";
    }

    private String news(BluetoothDevice d) {
        boolean on = connected(d);
        String s = news(on, wantOn, SystemClock.elapsedRealtime() - askedAt);
        if (s == null) asked = null;                    // done, or told for long enough
        return s;
    }

    /** What to say so long after a press, or null when there is nothing to add. */
    static String news(boolean on, boolean wanted, long since) {
        if (on == wanted || since >= WAIT + TOLD) return null;
        if (since < WAIT) return wanted ? "Connecting…" : "Disconnecting…";
        return wanted ? "Not found. Are they on?" : null;
    }

    /** Whether a press is still being carried out. */
    boolean busy() { return asked != null && SystemClock.elapsedRealtime() - askedAt < WAIT && connected(asked) != wantOn; }

    /** Connects d, or disconnects it. The call runs on worker, and refused runs there when Android says no at once. */
    void toggle(BluetoothDevice d, Executor worker, Runnable refused) {
        asked = d;
        wantOn = !connected(d);
        askedAt = SystemClock.elapsedRealtime();
        HeadphonesSound.asked(d, wantOn);
        BluetoothProfile by = audio;
        String call = wantOn ? "connect" : "disconnect";
        worker.execute(() -> { if (!ask(by, call, d)) refused.run(); });
    }

    /** After a refusal: nothing is on its way. */
    void forget() { asked = null; }

    @SuppressLint({"PrivateApi", "DiscouragedPrivateApi", "SoonBlockedPrivateApi"})
    private static boolean ask(BluetoothProfile by, String call, BluetoothDevice d) {
        try {
            return Boolean.TRUE.equals(BluetoothA2dp.class.getMethod(call, BluetoothDevice.class).invoke(by, d));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
