package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/** Which Nuvio is used when nobody has chosen: the first of these. */
public class M3NuvioTest {
    @Test
    public void officialBuildsComeBeforeForks() {
        assertEquals(Arrays.asList("com.nuvio.app", "com.nuvio.tv", "a.fork", "z.fork"),
                M3Data.nuvioOrder(Arrays.asList("z.fork", "com.nuvio.tv", "a.fork", "com.nuvio.app")));
    }

    @Test
    public void aForkAloneIsEnough() {
        assertEquals(Collections.singletonList("org.someone.nuviofork"),
                M3Data.nuvioOrder(Collections.singletonList("org.someone.nuviofork")));
    }
}
