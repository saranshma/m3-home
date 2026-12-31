package com.gathin.tvhome.m3;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The add-ons M3 Home reads its movies and shows from, in the person's order. Their links are private (Xperience's
 * carries a token): kept on this TV only, never logged, and never shown again once saved.
 */
final class Addons {
    /** Each one is asked for its lists and for every search, so not without end. */
    static final int MAX = 4;
    static final int MAX_NAME = 40;

    static final class Addon {
        final String link, name;
        final boolean on;
        Addon(String link, String name, boolean on) { this.link = link; this.name = name; this.on = on; }
    }

    private Addons() { }

    static boolean valid(String link) {
        return link != null && link.startsWith("https://") && link.endsWith("/manifest.json");
    }

    /** saved: what json() made. Before there could be several there was one link, on its own: only. */
    static List<Addon> parse(String saved, String only) {
        List<Addon> out = new ArrayList<>();
        if (saved == null) {
            if (only != null) out.add(new Addon(only, "", true));
            return out;
        }
        try {
            JSONArray a = new JSONArray(saved);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                out.add(new Addon(o.getString("link"), o.optString("name"), o.optBoolean("on", true)));
            }
        } catch (JSONException e) { /* what could be read */ }
        return out;
    }

    static String json(List<Addon> all) {
        JSONArray a = new JSONArray();
        try {
            for (Addon x : all) a.put(new JSONObject().put("link", x.link).put("name", x.name).put("on", x.on));
        } catch (JSONException e) { /* strings and a boolean: can't happen */ }
        return a.toString();
    }

    static List<String> links(List<Addon> all) {
        List<String> out = new ArrayList<>();
        for (Addon a : all) if (a.on) out.add(a.link);
        return out;
    }

    /** Adds one at the end. One that is there already is turned on, where it is. */
    static List<Addon> with(List<Addon> all, String link, String name) {
        List<Addon> out = new ArrayList<>(all);
        for (int i = 0; i < out.size(); i++)
            if (out.get(i).link.equals(link)) { out.set(i, new Addon(link, out.get(i).name, true)); return out; }
        out.add(new Addon(link, free(name, link, names(all)), true));
        return out;
    }

    /** The first-run setup's one link: takes the first one's place, and the others stay. */
    static List<Addon> withFirst(List<Addon> all, String link, String name) {
        for (Addon a : all) if (a.link.equals(link)) return with(all, link, name);
        List<Addon> out = new ArrayList<>(all);
        if (!out.isEmpty()) out.remove(0);
        out.add(0, new Addon(link, free(name, link, names(out)), true));
        return out;
    }

    /**
     * A name none of the others has: numbered when one does. Saved with the add-on, so that it stays the same when they
     * are moved, and the wrong one isn't removed.
     */
    private static String free(String name, String link, List<String> taken) {
        if (name.isEmpty()) name = host(link);
        String shown = name;
        for (int n = 2; taken.contains(shown); n++) shown = name + " " + n;
        return shown;
    }

    /** What each is called on screen. */
    static List<String> names(List<Addon> all) {
        List<String> out = new ArrayList<>();
        for (Addon a : all) out.add(free(a.name, a.link, out));
        return out;
    }

    /** For one saved before names were: only the host, as the rest of the link is private. */
    private static String host(String link) {
        String host = null;
        try {
            host = URI.create(link).getHost();
        } catch (IllegalArgumentException e) { /* no name in it */ }
        return host == null ? "Add-on" : host.contains("xperience") ? "Xperience" : host;
    }

    private static final Pattern OWN_NAME = Pattern.compile("^\\s*\"([^\"]*[^\"\\s][^\"]*)\"\\s*:");

    private static String shorter(String name) {
        name = name.trim();
        return name.length() > MAX_NAME ? name.substring(0, MAX_NAME).trim() : name;
    }

    /** With another name; an empty one goes back to the add-on's own. */
    static List<Addon> named(List<Addon> all, int at, String name) {
        List<Addon> out = new ArrayList<>(all);
        Addon a = out.remove(at);
        name = shorter(name);
        out.add(at, new Addon(a.link, name.isEmpty() ? "" : free(name, a.link, names(out)), a.on));
        return out;
    }

    /** The name in an add-on's manifest, or null when this isn't one. */
    static String nameIn(String manifest) {
        if (manifest == null) return null;
        try {
            JSONObject o = new JSONObject(manifest);
            if (!o.has("catalogs") && !o.has("resources")) return null;
            // Every Xperience add-on is called Xperience; the name the person gave theirs is in quotes before this.
            Matcher own = OWN_NAME.matcher(o.optString("description"));
            return shorter(own.find() ? own.group(1) : o.optString("name"));
        } catch (JSONException e) {
            return null;
        }
    }
}
