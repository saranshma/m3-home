package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** What the top left button does: the pick in Launcher settings, the install script's, or by the device. */
public class M3TopLeftTest {
    private static String of(String picked, String installed, boolean inputs) {
        return M3Data.topLeft(picked, installed, inputs, "a.b"::equals);
    }

    @Test
    public void automaticFollowsTheDevice() {
        assertEquals("inputs", of("", null, true));
        assertEquals("quick", of("", null, false));
    }

    @Test
    public void settingsWinOverTheInstallScript() {
        assertEquals("none", of("none", "quick", true));
        assertEquals("app:a.b", of("", "app:a.b", false));
    }

    @Test
    public void whatCannotWorkHereIsPassedOver() {
        assertEquals("quick", of("inputs", null, false));        // a stick has no inputs
        assertEquals("inputs", of("app:gone.app", null, true));  // the app was uninstalled
        assertEquals("quick", of("app:gone.app", "nonsense", false));
        assertEquals("none", of("app:gone.app", "none", false));
    }
}
