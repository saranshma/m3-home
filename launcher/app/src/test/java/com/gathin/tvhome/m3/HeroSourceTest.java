package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class HeroSourceTest {
    private static M3Data.Catalog cat(String type, String id) { return new M3Data.Catalog(type, id, id); }

    @Test
    public void moviesAndShowsTakeTurnsUpToTheLimit() {
        List<List<String>> l = Arrays.asList(Arrays.asList("m1", "m2", "m3"), Collections.singletonList("s1"));
        assertEquals(Arrays.asList("m1", "s1", "m2", "m3"), M3Data.inTurn(l, 10));
        assertEquals(Arrays.asList("m1", "s1", "m2"), M3Data.inTurn(l, 3));
        assertTrue(M3Data.inTurn(Collections.<List<String>>emptyList(), 3).isEmpty());
    }

    @Test
    public void anAddOnWithoutTheListsGivesItsFirst() {
        List<M3Data.Catalog> own = Arrays.asList(cat("movie", "popular"), cat("movie", "other"), cat("series", "new"));
        assertEquals("popular", M3Data.firstOf(own, "movie").id);
        assertEquals("new", M3Data.firstOf(own, "series").id);
        assertNull(M3Data.firstOf(null, "movie"));
        assertEquals("trending_movies", M3Data.heroCatalogs(M3Data.HERO_TRENDING).get(0).id);
        assertEquals("snoak_top100_series", M3Data.heroCatalogs(M3Data.HERO_TOP).get(1).id);
    }

    @Test
    public void onlyAPlainVideoIdReachesThePlayer() {
        assertEquals("1hrwbc5qCZ4", M3Data.videoId("https://www.youtube.com/watch?v=1hrwbc5qCZ4"));
        assertNull(M3Data.videoId("https://www.youtube.com/watch?v=x');alert(1)//"));
        assertNull(M3Data.videoId(null));
        assertTrue(!HeroTrailer.page("1hrwbc5qCZ4", false).contains("unMute"));
        assertTrue(HeroTrailer.page("1hrwbc5qCZ4", true).contains("unMute"));
    }
}
