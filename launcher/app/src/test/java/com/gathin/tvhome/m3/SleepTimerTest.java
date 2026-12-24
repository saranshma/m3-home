package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class SleepTimerTest {
    @Test
    public void goesThroughTheChoicesAndBackToOff() {
        int at = 0;
        for (int want : new int[]{15, 30, 60, 90, 120, 0}) assertEquals(want, at = SleepTimer.next(at));
    }

    @Test
    public void saysWhatIsLeft() {
        assertEquals("1 min left", SleepTimer.left(1));
        assertEquals("15 min left", SleepTimer.left(15 * 60_000));
        assertEquals("14 min left", SleepTimer.left(14 * 60_000 - 1));
        assertEquals("1 h left", SleepTimer.left(60 * 60_000));
        assertEquals("1 h 30 min left", SleepTimer.left(90 * 60_000));
    }
}
