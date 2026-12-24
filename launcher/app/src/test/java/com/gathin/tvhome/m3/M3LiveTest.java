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
