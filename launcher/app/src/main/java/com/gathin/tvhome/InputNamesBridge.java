package com.gathin.tvhome;

/** Lets the m3 home reach package-private helpers (input names, key-service repair) without widening them. */
public final class InputNamesBridge {
    private InputNamesBridge() {
    }

    public static String tidy(CharSequence raw) {
        return InputNames.tidy(raw);
    }

    /** restore_key_services for the m3 home: puts back the remote's helpers after a force stop, as MainActivity does. */
    public static void restoreKeyServices(android.content.Context context) {
        if (Config.load(context).restoreKeyServices) ServiceRepair.restore(context);
    }
}
