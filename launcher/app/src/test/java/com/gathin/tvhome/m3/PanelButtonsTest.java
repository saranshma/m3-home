package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class PanelButtonsTest {
    @Test
    public void nothingSavedIsTheUsualOrder() {
        assertEquals(PanelButtons.ALL, PanelButtons.order(""));
        assertTrue(PanelButtons.hidden("").isEmpty());
    }

    @Test
    public void savedOrderComesFirstAndNothingIsLostOrInvented() {
        List<String> got = PanelButtons.order("off,gone,sound,off");
        assertEquals(Arrays.asList("off", "sound", "network"), got.subList(0, 3));
        assertEquals(PanelButtons.ALL.size(), got.size());
        assertTrue(PanelButtons.hidden("gone,sound").equals(java.util.Collections.singleton("sound")));
    }

    @Test
    public void movingSkipsButtonsThisTvDoesNotHave() {
        List<String> shown = Arrays.asList("network", "sound", "off");
        List<String> got = PanelButtons.move(PanelButtons.ALL, shown, "network", 1);
        assertEquals("sound", got.get(0));
        assertEquals("network", got.get(PanelButtons.ALL.indexOf("sound")));
        assertEquals("bluetooth", got.get(1));
        assertEquals(PanelButtons.ALL, PanelButtons.move(PanelButtons.ALL, shown, "network", -1));
        assertEquals(PanelButtons.ALL, PanelButtons.move(PanelButtons.ALL, shown, "off", 1));
    }
}
