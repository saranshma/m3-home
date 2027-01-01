package com.gathin.tvhome.m3;

import android.content.Context;
import android.content.Intent;
import android.os.Build;

import com.gathin.tvhome.InputNamesBridge;
import com.gathin.tvhome.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Quick settings as the person set it up in Launcher settings: whether the gears open it at all (the two-row
 * Settings menu otherwise), which of its buttons show, and in what order.
 */
public final class PanelButtons {
    static final String ON = "quick_panel", ORDER = "panel_order", HIDDEN = "panel_hidden";
    static final String NETWORK = "network", BLUETOOTH = "bluetooth", HEADPHONES = "headphones", PICTURE = "picture", SOUND = "sound",
            CAPTIONS = "captions", TIMER = "timer", SCREENSAVER = "screensaver", OFF = "off";
    static final List<String> ALL = Arrays.asList(NETWORK, BLUETOOTH, HEADPHONES, PICTURE, SOUND, CAPTIONS, TIMER, SCREENSAVER, OFF);

    private PanelButtons() { }

    static boolean on(Context c) { return M3Data.opt(c, ON, true); }

    /** What both gears open: the panel, or the Settings menu when the panel is switched off. */
    public static Class<?> screen(Context c) { return on(c) ? M3Panel.class : M3SettingsMenu.class; }

    /** Every button in the saved order; ones it doesn't name (new in an update) come after, in their usual order. */
    static List<String> order(String saved) {
        Set<String> out = new LinkedHashSet<>();
        for (String id : saved.split(",")) if (ALL.contains(id)) out.add(id);
        out.addAll(ALL);
        return new ArrayList<>(out);
    }

    /** order with id moved one place among the buttons in shown; the ones this TV doesn't have keep their places. */
    static List<String> move(List<String> order, List<String> shown, String id, int by) {
        List<String> out = new ArrayList<>(order);
        int to = shown.indexOf(id) + by;
        if (!shown.contains(id) || to < 0 || to >= shown.size()) return out;
        String other = shown.get(to);
        int a = out.indexOf(id), b = out.indexOf(other);
        out.set(a, other);
        out.set(b, id);
        return out;
    }

    static Set<String> hidden(String saved) {
        Set<String> out = new LinkedHashSet<>(Arrays.asList(saved.split(",")));
        out.retainAll(ALL);
        return out;
    }

    static List<String> order(Context c) { return order(M3Data.optString(c, ORDER)); }

    static Set<String> hidden(Context c) { return hidden(M3Data.optString(c, HIDDEN)); }

    /** The buttons this TV can have, in the person's order, switched off ones too. */
    static List<String> here(Context c) {
        List<String> out = order(c);
        out.removeIf(id -> !possible(c, id));
        return out;
    }

    /** A button whose page this TV doesn't have is left out. Sleep timer and Turn off stay: see needsHelper(). */
    private static boolean possible(Context c, String id) {
        switch (id) {
            case BLUETOOTH: case PICTURE: case SOUND: return page(c, id) != null;
            case HEADPHONES: return Headphones.possible(c);
            case TIMER: case OFF: return Build.VERSION.SDK_INT >= 28;
            default: return true;
        }
    }

    /** These work through the launcher's accessibility helper, and wait for it to be on. */
    static boolean needsHelper(String id) {
        return (id.equals(TIMER) || id.equals(OFF)) && !InputNamesBridge.canSleep();
    }

    /** The TV's page behind a button. Network always has one: TV settings, where the TV has no page for it alone. */
    static Intent page(Context c, String id) {
        switch (id) {
            case NETWORK: return InputNamesBridge.networkSettings(c);
            case BLUETOOTH: return M3Home.bluetoothPage(c);
            case PICTURE: return InputNamesBridge.pictureSettings(c);
            case SOUND: return InputNamesBridge.soundSettings(c);
            default: return null;
        }
    }

    static String name(String id) {
        switch (id) {
            case NETWORK: return "Network";
            case BLUETOOTH: return "Bluetooth";
            case HEADPHONES: return "Headphones";
            case PICTURE: return "Picture";
            case SOUND: return "Sound";
            case CAPTIONS: return "Captions";
            case TIMER: return "Sleep timer";
            case SCREENSAVER: return "Screensaver";
            default: return "Turn off";
        }
    }

    static int icon(String id) {
        switch (id) {
            case NETWORK: return R.drawable.m3_ic_wifi;
            case BLUETOOTH: return R.drawable.m3_ic_bluetooth;
            case HEADPHONES: return R.drawable.m3_ic_headphones;
            case PICTURE: return R.drawable.m3_ic_tv;
            case SOUND: return R.drawable.m3_ic_volume;
            case CAPTIONS: return R.drawable.m3_ic_captions;
            case TIMER: return R.drawable.m3_ic_timer;
            case SCREENSAVER: return R.drawable.m3_ic_picture;
            default: return R.drawable.m3_ic_power;
        }
    }
}
