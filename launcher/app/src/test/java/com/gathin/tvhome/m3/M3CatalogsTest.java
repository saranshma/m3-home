package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Which of an add-on's catalogs become rows, and where. */
public class M3CatalogsTest {
    private static final String MANIFEST = "{\"catalogs\":["
            + "{\"type\":\"movie\",\"id\":\"trending_movies\",\"name\":\"Trending\"},"
            + "{\"type\":\"series\",\"id\":\"my/list 1\",\"name\":\" Cosy shows \"},"
            + "{\"type\":\"movie\",\"id\":\"find\",\"name\":\"Search\",\"extra\":[{\"name\":\"search\",\"isRequired\":true}]},"
            + "{\"type\":\"movie\",\"id\":\"old\",\"name\":\"Old\",\"extraRequired\":[\"genre\"]},"
            + "{\"type\":\"movie\",\"id\":\"own\",\"extra\":[{\"name\":\"search\"},{\"name\":\"skip\"}]},"
            + "{\"type\":\"movie\",\"id\":\"trending_movies\",\"name\":\"Twice\"},"
            + "{\"type\":\"anime\",\"id\":\"a\",\"name\":\"Anime\"},"
            + "{\"type\":\"tv\",\"id\":\"c\",\"name\":\"Channels\"},"
            + "{\"type\":\"Watchlist\",\"id\":\"w\",\"name\":\"Watchlist\"},"
            + "{\"name\":\"broken\"},7]}";

    private static List<String> names(List<M3Data.Catalog> l) {
        List<String> n = new ArrayList<>();
        for (M3Data.Catalog c : l) n.add(c.name);
        return n;
    }

    @Test
    public void homeRowsKeepTheAddonsOrderAndNames() {
        assertEquals(java.util.Arrays.asList("Trending", "Cosy shows", "own", "Anime", "Channels", "Watchlist"),
                names(M3Data.homeCatalogs(MANIFEST)));
    }

    @Test
    public void whatIsNotAManifestIsUnreadable() {
        assertNull(M3Data.homeCatalogs(null));
        assertNull(M3Data.homeCatalogs("<html>"));
        assertNull(M3Data.homeCatalogs("{}"));
        assertTrue(M3Data.homeCatalogs("{\"catalogs\":[]}").isEmpty());
    }

    @Test
    public void eachTypeGoesToItsTab() {
        List<M3Data.Catalog> all = M3Data.homeCatalogs(MANIFEST);
        Set<String> none = Collections.emptySet();
        assertEquals(java.util.Arrays.asList("Trending", "own"), names(M3Data.forTab(all, 1, none, 9)));
        assertEquals(java.util.Arrays.asList("Cosy shows", "Anime"), names(M3Data.forTab(all, 2, none, 9)));
        assertEquals(Collections.singletonList("Watchlist"), names(M3Data.forTab(all, 0, none, 9)));
    }

    @Test
    public void rowsAlreadyShownAreSkippedAndTheRestCapped() {
        List<M3Data.Catalog> all = M3Data.homeCatalogs(MANIFEST);
        Set<String> skip = new HashSet<>(Collections.singletonList("trending_movies"));
        assertEquals(Collections.singletonList("own"), names(M3Data.forTab(all, 1, skip, 9)));
        assertEquals(1, M3Data.forTab(all, 1, Collections.emptySet(), 1).size());
    }

    @Test
    public void idsAreSafeInLinksAndDontShareCacheFiles() {
        assertEquals("my%2Flist%201", M3Data.segment("my/list 1"));
        assertEquals("trending_movies", M3Data.segment("trending_movies"));
        assertEquals("movie_trending_movies.json", M3Data.cacheName("movie", "trending_movies"));
        assertNotEquals(M3Data.cacheName("movie", "list-1"), M3Data.cacheName("movie", "list1"));
        assertNotEquals(M3Data.cacheName("movie", "A"), M3Data.cacheName("movie", "B"));
    }
}
