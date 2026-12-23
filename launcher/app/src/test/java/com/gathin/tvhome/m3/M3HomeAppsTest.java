package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Which apps For you's row shows. */
public class M3HomeAppsTest {
    private static final List<String> ALL = Arrays.asList("a", "b", "c", "d", "e", "f", "g", "h", "i", "j", "k");

    @Test
    public void theFirstNineUntilSomethingIsChosen() {
        assertEquals(ALL.subList(0, 9), M3Data.homeApps(null, ALL));
        assertEquals(Arrays.asList("a", "b"), M3Data.homeApps(null, Arrays.asList("a", "a", "b")));   // two entries, one app
    }

    @Test
    public void whatWasChosenInItsOwnOrder() {
        assertEquals(Arrays.asList("k", "a"), M3Data.homeApps("k,a", ALL));
        assertEquals(Collections.singletonList("a"), M3Data.homeApps("gone,a", ALL));
    }

    @Test
    public void noneStaysNone() {
        assertEquals(Collections.emptyList(), M3Data.homeApps("", ALL));
    }
}
