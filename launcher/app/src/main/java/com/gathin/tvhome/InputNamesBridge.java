package com.gathin.tvhome;

/** Lets the m3 home reach package-private helpers (input names, key-service repair) without widening them. */
public final class InputNamesBridge {
    private InputNamesBridge() {
    }

    public static String tidy(CharSequence raw) {
        return InputNames.tidy(raw);
    }

    /** The TV's Settings, or the vendor's where nothing answers the standard intent. */
    public static android.content.Intent systemSettings(android.content.Context context) {
        return SystemSettings.intent(context, android.provider.Settings.ACTION_SETTINGS);
    }

    /** The TV's picture page, or null where it has none. */
    public static android.content.Intent pictureSettings(android.content.Context context) {
        return SystemSettings.picturePage(context);
    }

    /** The TV's sound page, or null where it has none. */
    public static android.content.Intent soundSettings(android.content.Context context) {
        return SystemSettings.page(context, "com.android.tv.action.VIEW_SOUND_SETTINGS",
                android.provider.Settings.ACTION_SOUND_SETTINGS);
    }

    /** The TV's network page, or its Settings where it has none. */
    public static android.content.Intent networkSettings(android.content.Context context) {
        android.content.Intent page = SystemSettings.page(context, android.provider.Settings.ACTION_WIFI_SETTINGS,
                android.provider.Settings.ACTION_WIRELESS_SETTINGS);
        return page != null ? page : systemSettings(context);
    }

    /** Whether a key is the remote's Settings button (settings_key_keycodes too), for when no helper took it first. */
    public static boolean isSettingsKey(android.content.Context context, int keyCode) {
        if (keyCode == android.view.KeyEvent.KEYCODE_SETTINGS) return true;
        for (int code : context.getResources().getIntArray(R.array.settings_key_keycodes)) if (keyCode == code) return true;
        return false;
    }

    /** Runs one of RemoteKeys' action words: "sleep", "screensaver", "wifi". */
    public static void action(android.content.Context context, String word) {
        // Google TV's own way first: on some sets (TCL, Android 14) the usual one opens and starts nothing.
        if ("screensaver".equals(word)) try {
            context.startActivity(new android.content.Intent("com.google.android.pano.action.SLEEP")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            return;
        } catch (android.content.ActivityNotFoundException | SecurityException ignored) { }
        RemoteKeys.act(context, word);
    }

    /** Whether "sleep" can work now: Android gives it to a running accessibility helper only, from Android 9. */
    public static boolean canSleep() {
        return android.os.Build.VERSION.SDK_INT >= 28 && (HomeKeyService.running != null || InputKeyService.running != null);
    }

    /** restore_key_services for the m3 home: puts back the remote's helpers after a force stop, as MainActivity does. */
    public static void restoreKeyServices(android.content.Context context) {
        if (Config.load(context).restoreKeyServices) ServiceRepair.restore(context);
    }
}
