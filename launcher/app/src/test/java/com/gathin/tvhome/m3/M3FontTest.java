package com.gathin.tvhome.m3;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;

public class M3FontTest {
    @Test public void displayFontsOnlyDrawTheBigTitles() {
        for (int f = 2; f < M3Font.ALL.length; f++) {
            assertEquals(f, M3Font.at(f, 900, 130));   // the title at the top of Home
            assertEquals(0, M3Font.at(f, 760, 112));   // a row's heading
            assertEquals(0, M3Font.at(f, 420, 100));   // a description
        }
        assertEquals(1, M3Font.at(1, 420, 100));       // Google Sans Flex is for all text
        assertEquals(0, M3Font.at(0, 900, 130));
    }

    @Test public void everyFontIsInTheApp() {
        for (String[] f : M3Font.ALL) assertTrue(f[0], new File("src/main/assets/fonts/" + f[1] + "-m3.ttf").isFile());
    }
}
