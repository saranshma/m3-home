package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Several add-ons: how they are saved, and how they share the rows (issue #1). */
public class AddonsTest {
    private static final String A = "https://a.example/1/manifest.json", B = "https://b.example/2/manifest.json",
            C = "https://c.example/3/manifest.json";

    private static List<String> all(List<Addons.Addon> l) {
        List<String> out = new ArrayList<>();
        for (Addons.Addon a : l) out.add(a.link.charAt(8) + ":" + a.name + ":" + a.on);
        return out;
    }

    private static M3Data.Catalog cat(int at, String type, String id) {
        M3Data.Catalog c = new M3Data.Catalog(type, id, id);
        c.at = at;
        return c;
    }

    private static List<String> ids(List<M3Data.Catalog> l) {
        List<String> out = new ArrayList<>();
        for (M3Data.Catalog c : l) out.add(c.at + c.id);
        return out;
    }

    @Test public void theOneLinkFromBeforeIsKept() {
        assertEquals(Collections.singletonList("a::true"), all(Addons.parse(null, A)));
        assertTrue(Addons.parse(null, null).isEmpty());
        assertTrue(Addons.parse("[]", A).isEmpty());                       // all removed since
        assertTrue(Addons.parse("broken", null).isEmpty());
    }

    @Test public void savedAndReadTheSame() {
        List<Addons.Addon> l = Arrays.asList(new Addons.Addon(A, "One \"1\"", true), new Addons.Addon(B, "", false));
        assertEquals(all(l), all(Addons.parse(Addons.json(l), null)));
        assertEquals(Collections.singletonList(A), Addons.links(l));       // B is off
    }

    @Test public void addingPutsItLastAndTheSameLinkOnlyOnce() {
        List<Addons.Addon> l = Addons.with(Addons.parse(null, A), B, "Two");
        assertEquals(Arrays.asList("a::true", "b:Two:true"), all(l));
        l.set(0, new Addons.Addon(A, "One", false));
        assertEquals(Arrays.asList("a:One:true", "b:Two:true"), all(Addons.with(l, A, "New name")));
    }

    @Test public void setupTakesTheFirstPlaceAndKeepsTheRest() {
        List<Addons.Addon> l = Addons.with(Addons.parse(null, A), B, "Two");
        assertEquals(Arrays.asList("c:Three:true", "b:Two:true"), all(Addons.withFirst(l, C, "Three")));
        assertEquals(Arrays.asList("a::true", "b:Two:true"), all(Addons.withFirst(l, B, "Two")));
        assertEquals(Collections.singletonList("a:x:true"), all(Addons.withFirst(new ArrayList<>(), A, "x")));
    }

    @Test public void namesNeverShowTheLinkAndNeverRepeat() {
        assertEquals(Arrays.asList("Xperience", "Xperience 2", "b.example"), Addons.names(Arrays.asList(
                new Addons.Addon("https://xperience-app.com/secret/manifest.json", "", true),
                new Addons.Addon(A, "Xperience", true), new Addons.Addon(B, "", true))));
    }

    @Test public void aNameStaysWithItsAddonWhenTheyAreMoved() {
        List<Addons.Addon> l = Addons.parse(null, "https://xperience-app.com/x/manifest.json");
        l = Addons.with(Addons.with(l, B, "Xperience"), C, "Xperience");
        assertEquals(Arrays.asList("Xperience", "Xperience 2", "Xperience 3"), Addons.names(l));
        Collections.reverse(l);
        assertEquals(Arrays.asList("Xperience 3", "Xperience 2", "Xperience"), Addons.names(l));
        assertEquals(Arrays.asList("Xperience 3", "Xperience 2", "Xperience"), Addons.names(Addons.with(l, B, "Xperience")));
    }

    @Test public void theNameGivenInXperienceIsUsed() {
        String x = "{\"catalogs\":[],\"name\":\"Xperience\",\"description\":\"%s\"}";
        assertEquals("Film night", Addons.nameIn(String.format(x, "\\\"Film night\\\": custom movie & series catalogs")));
        assertEquals("Xperience", Addons.nameIn(String.format(x, "The \\\"best\\\": lists")));
        assertEquals("Xperience", Addons.nameIn(String.format(x, "\\\" \\\": lists")));
        assertEquals("Xperience", Addons.nameIn(String.format(x, "")));
    }

    @Test public void renaming() {
        List<Addons.Addon> l = Addons.with(Addons.parse(null, A), B, "Two");
        l = Addons.named(l, 0, "  Mine ");
        assertEquals(Arrays.asList("a:Mine:true", "b:Two:true"), all(l));
        assertEquals(all(l), all(Addons.named(l, 0, "Mine")));             // its own name isn't taken
        assertEquals("Two 2", Addons.names(Addons.named(l, 0, "Two")).get(0));
        assertEquals("a.example", Addons.names(Addons.named(l, 0, " ")).get(0));
    }

    @Test public void onlyAnAddonsManifestHasAName() {
        assertEquals("Lists", Addons.nameIn("{\"catalogs\":[],\"name\":\" Lists \"}"));
        assertEquals("", Addons.nameIn("{\"resources\":[]}"));
        assertNull(Addons.nameIn("{\"name\":\"x\"}"));
        assertNull(Addons.nameIn("<html>\"catalogs\"</html>"));
        assertNull(Addons.nameIn(null));
        assertTrue(Addons.valid(A));
        assertFalse(Addons.valid("http://a.example/manifest.json"));
    }

    @Test public void theSameListFromASecondAddonIsLeftOut() {
        List<M3Data.Catalog> one = Arrays.asList(cat(0, "movie", "top"), cat(0, "movie", "recs_a")),
                two = Arrays.asList(cat(1, "movie", "top"), cat(1, "movie", "recs_a"), cat(1, "series", "top"));
        assertEquals(Arrays.asList("0top", "0recs_a", "1recs_a", "1top"), ids(M3Data.together(Arrays.asList(one, null, two))));
        assertNull(M3Data.together(Arrays.asList(null, null)));
    }

    @Test public void addonsShareATabEqually() {
        List<M3Data.Catalog> l = new ArrayList<>();
        for (int i = 0; i < 20; i++) l.add(cat(0, "movie", "a" + i));
        assertEquals(15, M3Data.forTab(l, 1, Collections.emptySet(), 15).size());
        for (int i = 0; i < 20; i++) l.add(cat(1, "movie", "b" + i));
        for (int i = 0; i < 20; i++) l.add(cat(2, "movie", "c" + i));
        List<M3Data.Catalog> got = M3Data.forTab(l, 1, Collections.emptySet(), 15);
        assertEquals(30, got.size());
        assertEquals("1b0", ids(got).get(10));
    }

    @Test public void forYouHasSomethingFromEachAddon() {
        Set<String> asked = new HashSet<>(Collections.singletonList("known"));
        List<M3Data.Catalog> l = Arrays.asList(cat(0, "movie", "known"), cat(0, "movie", "m"), cat(0, "mixed", "x"),
                cat(1, "series", "s"), cat(1, "movie", "m2"), cat(1, "mixed", "y"));
        assertEquals(Arrays.asList("0x", "1m2", "1s", "1y"), ids(M3Data.forYou(l, asked, 15)));
    }
}
