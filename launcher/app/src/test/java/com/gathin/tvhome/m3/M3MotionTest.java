package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class M3MotionTest {
    private static int[] icon(int ground, int mark, int marks) {
        int[] px = new int[24 * 14];
        Arrays.fill(px, ground);
        Arrays.fill(px, 0, marks, mark);
        return px;
    }

    @Test
    public void aMarkOnWhiteGivesItsOwnColour() {
        int c = M3Motion.glowColor(icon(0xFFFFFFFF, 0xFFFF0000, 40), 1);
        assertEquals(255, c >> 16 & 255);
        assertTrue((c >> 8 & 255) < 60 && (c & 255) < 60);
    }

    @Test
    public void aDarkColourGlowsLight() {
        int c = M3Motion.glowColor(icon(0xFF101010, 0xFF002060, 200), 1);
        assertEquals(255, c & 255);
    }

    @Test
    public void blackAndWhiteTakesTheFallback() {
        assertEquals(7, M3Motion.glowColor(icon(0xFFFFFFFF, 0xFF000000, 100), 7));
        assertEquals(7, M3Motion.glowColor(new int[24 * 14], 7));
    }
}
