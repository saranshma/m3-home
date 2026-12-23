package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** The Google Assistant setting: what it says about memory, and the checks before it changes the TV. */
public class M3AssistantTest {
    private static final String FULL = "a.b/a.b.Key", BRIEF = "a.b/.Key";

    @Test
    public void warnsAboutReloadsOnlyWhenMemoryIsShort() {
        assertTrue(M3Assistant.memoryNote(1_966_104L * 1024).contains("about 2 GB,"));
        assertTrue(M3Assistant.memoryNote(2_451_284L * 1024).contains("about 2.5 GB,"));
        assertFalse(M3Assistant.memoryNote(3_900_000_000L).contains("reload"));
    }

    @Test
    public void addsTheHelperOnceAndKeepsTheOthers() {
        assertEquals(BRIEF, M3Assistant.withService("null", FULL, BRIEF));
        assertEquals(BRIEF, M3Assistant.withService("", FULL, BRIEF));
        assertEquals("x/.Y:" + BRIEF, M3Assistant.withService("x/.Y", FULL, BRIEF));
        assertEquals("x/.Y:" + FULL, M3Assistant.withService("x/.Y:" + FULL, FULL, BRIEF));
    }

    @Test
    public void keepsGooglesLauncherWhereTheKeyServiceNeedsIt() {
        String key = "package:com.smartdevice.global.service\r\n", two = "UserInfo{0:a}\r\nUserInfo{10:b}\r\n";
        assertFalse(M3Assistant.safeToTurnOff(key + two + "probed\r\n"));
        assertTrue(M3Assistant.safeToTurnOff(two + "probed\r\n"));
        assertTrue(M3Assistant.safeToTurnOff(key + "UserInfo{0:a}\r\nprobed\r\n"));
        assertFalse(M3Assistant.safeToTurnOff(""));              // no answer: leave it alone
    }
}
