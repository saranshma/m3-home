package com.gathin.tvhome.m3;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;

import com.gathin.tvhome.InputNamesBridge;

/**
 * Quick settings' sleep timer: turns the TV off after a while. It lives in the launcher's process, which the remote's
 * button helper keeps running, and only while the TV is on: turning the TV off by hand ends it.
 */
final class SleepTimer {
    static final int[] MINUTES = {0, 15, 30, 60, 90, 120};
    private static final long MINUTE = 60_000L;

    private static Handler main;                      // created on first use: the unit tests have no Looper
    private static long endAt;                        // elapsedRealtime, 0 when off
    private static int chosen;
    private static BroadcastReceiver screen;
    private static Runnable warn, sleep;

    private SleepTimer() { }

    static boolean on() { return endAt != 0; }

    /** The choice after this one; past the longest it's off again. */
    static int next(int minutes) {
        for (int m : MINUTES) if (m > minutes) return m;
        return 0;
    }

    /** "45 min left"; the last minute counts as one. */
    static String left(long ms) {
        long min = Math.max(1, (ms + MINUTE - 1) / MINUTE);
        return min < 60 ? min + " min left" : min / 60 + " h" + (min % 60 == 0 ? "" : " " + min % 60 + " min") + " left";
    }

    static String status() { return on() ? left(endAt - SystemClock.elapsedRealtime()) : "Off"; }

    static void step(Context c) { set(c.getApplicationContext(), next(on() ? chosen : 0)); }

    private static void set(Context app, int minutes) {
        cancel(app);
        if (minutes == 0) return;
        chosen = minutes;
        if (main == null) main = new Handler(Looper.getMainLooper());
        endAt = SystemClock.elapsedRealtime() + minutes * MINUTE;
        screen = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { cancel(app); }
        };
        app.registerReceiver(screen, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        warn = () -> Toast.makeText(app, "Sleep timer: the TV turns off in a minute", Toast.LENGTH_LONG).show();
        sleep = () -> {
            cancel(app);
            InputNamesBridge.action(app, "sleep");
        };
        main.postDelayed(warn, (minutes - 1) * MINUTE);
        main.postDelayed(sleep, minutes * MINUTE);
    }

    private static void cancel(Context app) {
        endAt = 0;
        if (warn != null) main.removeCallbacks(warn);
        if (sleep != null) main.removeCallbacks(sleep);
        if (screen != null) app.unregisterReceiver(screen);
        screen = null;
    }
}
