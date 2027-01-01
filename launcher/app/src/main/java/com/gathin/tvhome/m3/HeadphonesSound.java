package com.gathin.tvhome.m3;

import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.provider.Settings;
import android.widget.Toast;

/**
 * Most TVs send the sound to headphones once they connect. TCL TVs send it where their own Sound output setting says, and
 * its Auto never picks Bluetooth, so the soundbar keeps playing. So once the Headphones button has connected some, this
 * moves that setting to Bluetooth, and back when they disconnect for any reason (switched off, out of reach, standby),
 * as the TV would stay silent otherwise. Headphones that connect by themselves change nothing. Android calls this when a
 * Bluetooth audio device comes or goes; nothing runs in between. On TVs without the setting it does nothing.
 */
public final class HeadphonesSound extends BroadcastReceiver {
    private static final String OUT = "tcl_device_out_type", BEFORE = "phones_sound_before", WHOSE = "phones_sound_whose";

    /** Where the sound goes, and whose doing that is. */
    static final class Route {
        static final int NONE = 0, AUTO = 1, BLUETOOTH = 4;

        /** The TV's setting; NONE on a TV without it. */
        int out;
        /** What it was before the button moved it, and for which headphones; NONE and "" when it didn't. */
        int before;
        String whose;

        Route(int out, int before, String whose) {
            this.out = out;
            this.before = before;
            this.whose = whose;
        }

        /** The button connected these. Already on Bluetooth for another pair, they take over from it. */
        void connected(String these) {
            if (out == NONE || out == BLUETOOTH && before == NONE) return;
            if (out != BLUETOOTH) before = out;
            out = BLUETOOTH;
            whose = these;
        }

        /** pressed: by the button, which also takes back a Bluetooth output picked by hand, or the TV goes silent. */
        void disconnected(String these, boolean pressed) {
            boolean ours = before != NONE && these.equals(whose);
            if (!ours && (before != NONE || !pressed)) return;
            if (out == BLUETOOTH) out = ours ? before : AUTO;      // else it was changed on the TV meanwhile, and stays
            before = NONE;
            whose = "";
        }
    }

    /** The button's last press. Good for as long as connecting may take, so it isn't saved. */
    private static String askedFor = "";
    private static boolean askedOn;
    private static long askedAt;

    static void asked(BluetoothDevice d, boolean on) {
        askedFor = d.getAddress();
        askedOn = on;
        askedAt = SystemClock.elapsedRealtime();
    }

    private static boolean asked(String these, boolean on) {
        return these.equals(askedFor) && on == askedOn && SystemClock.elapsedRealtime() - askedAt < Headphones.WAIT;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        if (!BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED.equals(i.getAction())) return;
        BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
        if (d == null) return;
        String these = d.getAddress();
        int state = i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1);
        Route r = read(c);
        if (state == BluetoothProfile.STATE_CONNECTED && asked(these, true)) {
            r.connected(these);
            if (!save(c, r)) Toast.makeText(c, "Connected. To hear them, set the TV's Sound output to Bluetooth.", Toast.LENGTH_LONG).show();
        } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
            r.disconnected(these, asked(these, false));
            save(c, r);
        }
    }

    /** Nothing is connected. If the TV lost power before it could say so, the sound is still on headphones that are gone. */
    static void stranded(Context c) {
        Route r = read(c);
        r.disconnected(r.whose, false);
        save(c, r);
    }

    private static Route read(Context c) {
        return new Route(Settings.Global.getInt(c.getContentResolver(), OUT, Route.NONE),
                M3Data.optInt(c, BEFORE, Route.NONE), M3Data.optString(c, WHOSE));
    }

    /** False without the permission that only the install script or a computer can give; then nothing is kept. */
    private static boolean save(Context c, Route r) {
        Route old = read(c);
        try {
            if (r.out != old.out && !Settings.Global.putInt(c.getContentResolver(), OUT, r.out)) return false;
        } catch (SecurityException e) {
            return false;
        }
        if (r.before != old.before || !r.whose.equals(old.whose))      // not setOpt(): Home would rebuild its page for it
            c.getSharedPreferences(M3Data.PREFS, Context.MODE_PRIVATE).edit().putInt(BEFORE, r.before).putString(WHOSE, r.whose).apply();
        return true;
    }
}
