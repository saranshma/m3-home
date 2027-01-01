package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;

import com.gathin.tvhome.m3.HeadphonesSound.Route;

import org.junit.Test;

public class HeadphonesSoundTest {
    private static final int EARC = 16;

    private static Route on(int out) { return new Route(out, Route.NONE, ""); }

    private static void is(int out, int before, String whose, Route r) {
        assertEquals(out + " " + before + " " + whose, r.out + " " + r.before + " " + r.whose);
    }

    @Test public void theSoundFollowsThemAndGoesBack() {
        for (int was : new int[]{Route.AUTO, EARC}) {
            Route r = on(was);
            r.connected("A");
            is(Route.BLUETOOTH, was, "A", r);
            r.disconnected("A", false);
            is(was, Route.NONE, "", r);
        }
    }

    @Test public void switchingPairsKeepsTheSoundOnTheNewOne() {
        Route r = on(EARC);                            // the new pair is there before the old one has gone
        r.connected("A");
        r.connected("B");
        r.disconnected("A", false);
        is(Route.BLUETOOTH, EARC, "B", r);
        r.disconnected("B", false);
        is(EARC, Route.NONE, "", r);

        r.connected("A");                              // and after
        r.disconnected("A", false);
        r.connected("B");
        is(Route.BLUETOOTH, EARC, "B", r);
    }

    @Test public void anOutputPickedOnTheTvStays() {
        Route r = on(Route.AUTO);
        r.connected("A");
        r.out = EARC;
        r.disconnected("A", false);
        is(EARC, Route.NONE, "", r);
    }

    @Test public void bluetoothPickedByHandIsOnlyUndoneByTheButton() {
        Route r = on(Route.BLUETOOTH);
        r.connected("A");
        is(Route.BLUETOOTH, Route.NONE, "", r);
        r.disconnected("A", false);
        is(Route.BLUETOOTH, Route.NONE, "", r);
        r.disconnected("A", true);
        is(Route.AUTO, Route.NONE, "", r);
    }

    @Test public void anotherDeviceLeavingChangesNothing() {
        Route r = on(Route.AUTO);
        r.disconnected("speaker", false);
        is(Route.AUTO, Route.NONE, "", r);
        r.connected("A");
        r.disconnected("speaker", true);
        is(Route.BLUETOOTH, Route.AUTO, "A", r);
    }

    @Test public void aTvWithoutTheSettingIsLeftAlone() {
        Route r = on(Route.NONE);
        r.connected("A");
        r.disconnected("A", true);
        is(Route.NONE, Route.NONE, "", r);
    }
}
