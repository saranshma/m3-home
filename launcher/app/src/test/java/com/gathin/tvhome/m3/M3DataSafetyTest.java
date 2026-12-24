package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class M3DataSafetyTest {
    @Test public void onlyARealAnswerIsSaved() {
        assertTrue(M3Data.hasList("{\"metas\":[]}", "metas"));
        assertFalse(M3Data.hasList("{\"err\":\"rate limited\"}", "metas"));
        assertFalse(M3Data.hasList("<html>Sign in to this Wi-Fi</html>", "metas"));
        assertFalse(M3Data.hasList("{\"metas\":", "metas"));
        assertFalse(M3Data.hasList(null, "metas"));
    }

    @Test public void onlyTheNewestChannelsAreRemembered() {
        Map<String, Object> prefs = new HashMap<>();
        for (int i = 0; i < 33; i++) prefs.put("seen_" + i, (long) i);
        prefs.put("seen_odd", "text");
        prefs.put("home_apps", "a,b");
        List<String> drop = M3Data.seenToDrop(prefs);
        assertEquals(java.util.Arrays.asList("seen_2", "seen_1", "seen_0"), drop);
    }

    @Test public void aRowIsOnlyReplacedWhenItChanged() {
        List<M3Data.Item> a = titles("One", "Two"), b = titles("One", "Two"), c = titles("Two", "One");
        assertTrue(M3Data.sameTitles(a, b));
        assertFalse(M3Data.sameTitles(a, c));
        assertFalse(M3Data.sameTitles(a, titles("One")));
    }

    private static List<M3Data.Item> titles(String... names) {
        List<M3Data.Item> l = new ArrayList<>();
        for (String n : names) {
            M3Data.Item i = new M3Data.Item();
            i.title = n;
            l.add(i);
        }
        return l;
    }
}
