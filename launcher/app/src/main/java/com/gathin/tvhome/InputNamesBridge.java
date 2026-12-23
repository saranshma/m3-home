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

    /** Whether a key is the remote's Settings button (settings_key_keycodes too), for when no helper took it first. */
    public static boolean isSettingsKey(android.content.Context context, int keyCode) {
        if (keyCode == android.view.KeyEvent.KEYCODE_SETTINGS) return true;
        for (int code : context.getResources().getIntArray(R.array.settings_key_keycodes)) if (keyCode == code) return true;
        return false;
    }

    /** Runs one of RemoteKeys' action words: "sleep", "screensaver", "wifi". */
    public static void action(android.content.Context context, String word) {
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
