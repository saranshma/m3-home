package com.gathin.tvhome.m3;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** The Live tab's rows, from what Live TV apps publish. */
public class M3LiveTest {
    @Test public void aCardTheAppDrewIsNotALogo() {
        org.junit.Assert.assertTrue(M3Live.drawn("content://app.onetube.tv.launcherimg/a.png", "app.onetube.tv"));
        org.junit.Assert.assertTrue(M3Live.drawn("content://com.nuvio.livetv.launcherimg/a.png", "com.nuvio.livetv"));
        org.junit.Assert.assertFalse(M3Live.drawn("https://logos.example/a.png", "app.onetube.tv"));
        org.junit.Assert.assertFalse(M3Live.drawn("content://" + M3Data.SPARKLE + ".logo/1", M3Data.SPARKLE));
        org.junit.Assert.assertFalse(M3Live.drawn(null, "app.onetube.tv"));
    }

    @Test
    public void rowsAreKnownByTheirNames() {
        assertEquals(M3Live.RECENT, M3Live.kind("Recent channels"));                 // Sparkle TV
        assertEquals(M3Live.RECENT, M3Live.kind("Recently Watched Channels"));       // Nuvio + IPTV
        assertEquals(M3Live.FAVOURITES, M3Live.kind("Favorite Channels"));
        assertEquals(M3Live.SPORTS, M3Live.kind("Live Now in Sports"));
        assertEquals(M3Live.NONE, M3Live.kind("Continue Watching"));
        assertEquals(M3Live.NONE, M3Live.kind("Recordings"));
        assertEquals(M3Live.NONE, M3Live.kind(null));
    }

    @Test
    public void whatIsNotOnNowIsLeftOut() {
        assertTrue(M3Live.skip("Next Event: Something at 04:53PM on Dec 26"));
        assertTrue(M3Live.skip(null));
        assertFalse(M3Live.skip("Wyoming at Tulane"));
    }

    @Test
    public void progressOnlyWhileItIsOn() {
        assertEquals(.5f, M3Live.progress(100, 200, 150), .001f);
        assertEquals(-1, M3Live.progress(100, 200, 200), 0);
        assertEquals(-1, M3Live.progress(100, 200, 50), 0);
        assertEquals(-1, M3Live.progress(0, 0, 50), 0);
    }

    private static final long H = 3600_000L;

    @Test
    public void lastNightsGamesAreOver() {
        assertFalse(M3Live.over(0, 0, "Channel  ·  NFL", 4 * H));
        assertTrue(M3Live.over(0, 0, "Channel  ·  NFL", 6 * H));
        assertTrue(M3Live.over(0, 0, null, 6 * H));
        assertFalse(M3Live.over(0, 0, "Channel  ·  International Cricket", 8 * H));   // a whole day's play
        assertTrue(M3Live.over(0, 0, "Channel  ·  International Cricket", 10 * H));
    }

    @Test
    public void anEndTimeDecidesWhenThereIsOne() {
        assertFalse(M3Live.over(9 * H, 0, "Channel", 8 * H));
        assertTrue(M3Live.over(9 * H, 8 * H, "Channel", 9 * H));
    }

    @Test
    public void aGameOnAChannelHasNoTimesOfItsOwn() {
        assertEquals(9 * H, M3Live.end("TLC  ·  Until 11:00 pm", 9 * H));
        assertEquals(0, M3Live.end("SPORTS GRID", 9 * H));      // left over from the programme before the game
    }

    @Test
    public void aGameKeepsItsFirstTimeUntilItGoes() {
        java.util.Map<String, Long> t = M3Live.since(new java.util.HashMap<>(), java.util.Collections.singleton("a"), 1 * H);
        t = M3Live.since(t, new java.util.HashSet<>(java.util.Arrays.asList("a", "b")), 2 * H);
        assertEquals((Long) (1 * H), t.get("a"));
        assertEquals((Long) (2 * H), t.get("b"));
        t = M3Live.since(t, java.util.Collections.singleton("b"), 3 * H);
        assertFalse(t.containsKey("a"));
        t = M3Live.since(t, java.util.Collections.singleton("a"), 4 * H);
        assertEquals((Long) (4 * H), t.get("a"));
        assertEquals((Long) (1 * H), M3Live.since(t, java.util.Collections.singleton("a"), 1 * H).get("a"));   // the clock went back
    }

    @Test
    public void theCardsTwoLines() {
        assertArrayEquals(new String[]{"TLC", "Until 11:00 pm"}, M3Live.lines("TLC  ·  Until 11:00 pm"));
        assertArrayEquals(new String[]{"TLC", null}, M3Live.lines("TLC"));
        assertArrayEquals(new String[]{null, null}, M3Live.lines(" "));
    }

    @Test
    public void whatIsPlayingGoesFirstInItsOwnAppsRow() {
        List<M3Data.Row> rows = new ArrayList<>();
        for (String pkg : new String[]{"a", "b"}) {
            M3Data.Row r = new M3Data.Row(M3Live.TITLES[M3Live.RECENT], M3Data.LAND);
            r.pkg = pkg;
            r.items = new ArrayList<>();
            M3Data.Item ch = new M3Data.Item();
            ch.title = "TLC";
            ch.wide = pkg;
            r.items.add(ch);
            rows.add(r);
        }
        M3Data.Item now = new M3Data.Item();
        now.title = "A programme";
        now.meta = "tlc";
        M3Live.addOnNow(rows, now, "b");
        assertEquals(1, rows.get(0).items.size());
        assertSame(now, rows.get(1).items.get(0));
        assertEquals("b", now.wide);
        M3Live.addOnNow(rows, now, "c");
        assertEquals(3, rows.size());
        assertSame(now, rows.get(0).items.get(0));
    }
}
