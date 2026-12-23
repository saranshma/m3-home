package com.gathin.tvhome.m3;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import com.gathin.tvhome.HomeKeyService;

import java.io.IOException;
import java.util.Locale;

/**
 * Google Assistant's answers on Google TV. The Assistant hears and speaks by itself, but the page it shows an answer
 * on belongs to Google's own launcher (launcherx). With that launcher turned off, as it is when M3 Home is the TV's
 * real Home, the answer has nowhere to open. On: Google's launcher runs again and the Home button helper sends Home
 * here. Off: Google's launcher is disabled and M3 Home is the real Home.
 *
 * An app can't switch another one on or off, so both go through the TV's own debugging (LocalAdb).
 */
final class M3Assistant {
    static final String GOOGLE_HOME = "com.google.android.apps.tv.launcherx";
    /** Skyworth/Coocaa's key service: with a second Android user it crashes once launcherx is off (#2973). */
    private static final String KEY_SERVICE = "package:com.smartdevice.global.service";
    /** Below this, 130 MB is enough to make apps reload more often. */
    private static final long LOW_MEMORY = 3_000_000_000L;
    private static final String HOME_QUERY =
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME";

    private M3Assistant() { }

    /** A reason to show the person as it is. */
    static final class Refused extends IOException {
        Refused(String message) { super(message); }
    }

    /** Only Google TV's launcher holds the answer page; elsewhere there is nothing to switch. */
    static boolean available(Context c) {
        try {
            c.getPackageManager().getApplicationInfo(GOOGLE_HOME, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Read from the TV each time: setup and the install script change it too. */
    static boolean on(Context c) {
        try {
            return c.getPackageManager().getApplicationInfo(GOOGLE_HOME, 0).enabled;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Home's microphone: hidden while the setting is off, as answers wouldn't show. TVs without the setting keep it. */
    static boolean showMic(Context c) {
        return !available(c) || on(c);
    }

    static String memoryNote(Context c) {
        ActivityManager.MemoryInfo m = new ActivityManager.MemoryInfo();
        c.getSystemService(ActivityManager.class).getMemoryInfo(m);
        return memoryNote(m.totalMem);
    }

    static String memoryNote(long total) {
        String s = "It uses about 130 MB of memory in the background, which Android can clear when an app needs it.";
        if (total >= LOW_MEMORY) return s;
        double gb = Math.round(total / 5e8) / 2.0;
        return s + " This TV has about " + (gb == Math.rint(gb) ? String.valueOf((long) gb)
                : String.format(Locale.ROOT, "%.1f", gb)) + " GB, so apps may have to reload more often.";
    }

    /** The helper takes Home first and Google's launcher starts last, so Home is never left with Google's. */
    static void turnOn(Context c, LocalAdb adb) throws IOException, InterruptedException {
        SharedPreferences prefs = c.getSharedPreferences("m3", Context.MODE_PRIVATE);
        String before = prefs.getString("stock_home_redirect", "");
        prefs.edit().putString("stock_home_redirect", GOOGLE_HOME).commit();
        boolean ready = false;
        try {
            String list = adb.shell("settings get secure enabled_accessibility_services").trim();
            String with = withService(list, new ComponentName(c, HomeKeyService.class));
            if (!with.equals(list)) adb.shell("settings put secure enabled_accessibility_services '" + with + "'");
            adb.shell("settings put secure accessibility_enabled 1");
            for (int i = 0; i < 40 && !HomeKeyService.isRunning(); i++) Thread.sleep(200);
            if (!HomeKeyService.isRunning()) throw new Refused("The Home button helper didn't start, so nothing was "
                    + "switched on. Turn on “M3 Home button” in Accessibility and try again.");
            reloadHelper();
            adb.shell("pm enable --user 0 " + GOOGLE_HOME);
            if (!on(c)) throw new Refused("The TV didn't let Google's launcher be turned on.");
            ready = true;
        } finally {
            if (!ready) {
                prefs.edit().putString("stock_home_redirect", before).commit();
                reloadHelper();
            }
        }
    }

    static void turnOff(Context c, LocalAdb adb) throws IOException {
        String pkg = c.getPackageName();
        String probe = adb.shell("pm list packages --user 0 com.smartdevice.global.service && pm list users && echo probed");
        if (!safeToTurnOff(probe)) throw new Refused("On this TV, turning off Google's launcher can break the remote's "
                + "app buttons, so it stays on.");
        adb.shell("cmd package set-home-activity --user 0 " + pkg + "/" + M3Home.class.getName());
        adb.shell("pm disable-user --user 0 " + GOOGLE_HOME);
        if (!M3Setup.lastLine(adb.shell(HOME_QUERY)).startsWith(pkg + "/")) {   // Home would be left to nothing
            adb.shell("pm enable --user 0 " + GOOGLE_HOME);
            throw new Refused("Home didn't move to M3 Home, so Google's launcher stays on.");
        }
        if (on(c)) throw new Refused("The TV didn't let Google's launcher be turned off.");
    }

    /** The accessibility list with this service on it; whatever else is there stays, in its order. */
    static String withService(String list, ComponentName service) {
        return withService(list, service.flattenToString(), service.flattenToShortString());
    }

    static String withService(String list, String full, String brief) {
        if (list.isEmpty() || list.equals("null")) return brief;
        for (String s : list.split(":")) if (s.equalsIgnoreCase(full) || s.equalsIgnoreCase(brief)) return list;
        return list + ":" + brief;
    }

    /** The install script's check: an unanswered probe counts as unsafe. */
    static boolean safeToTurnOff(String probe) {
        boolean answered = false, keyService = false;
        int users = 0;
        for (String l : probe.split("\n")) {
            String s = l.trim();
            if (s.equals("probed")) answered = true;
            if (s.equals(KEY_SERVICE)) keyService = true;
            if (s.contains("UserInfo{")) users++;
        }
        return answered && !(keyService && users > 1);
    }

    private static void reloadHelper() {
        new Handler(Looper.getMainLooper()).post(HomeKeyService::reload);
    }
}
