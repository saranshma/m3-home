package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class HeadphonesTest {
    @Test public void saysWhatAPressIsDoing() {
        assertEquals("Connecting…", Headphones.news(false, true, 0));
        assertEquals("Disconnecting…", Headphones.news(true, false, 500));
    }

    @Test public void saysNothingOnceItIsDone() {
        assertNull(Headphones.news(true, true, 900));
        assertNull(Headphones.news(false, false, 900));
    }

    @Test public void headphonesThatNeverAnswerAreNotFoundForAWhile() {
        assertEquals("Not found. Are they on?", Headphones.news(false, true, Headphones.WAIT));
        assertNull(Headphones.news(false, true, Headphones.WAIT + Headphones.TOLD));
        assertNull(Headphones.news(true, false, Headphones.WAIT));
    }
}
