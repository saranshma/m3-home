package com.gathin.tvhome.m3;

/**
 * The fonts to choose from in Launcher settings. The first two draw all text: Roboto Flex, and Google Sans
 * Flex in its rounded cut. The others are the display fonts Material 3's type pages show: they only draw the largest
 * text, and Roboto Flex keeps the rest easy to read from the sofa.
 */
final class M3Font {
    private M3Font() { }

    static final String KEY = "font";
    /** Name, file, what the setting says about it. The place in this list is what's saved: add new ones at the end. */
    static final String[][] ALL = {
            {"Roboto Flex", "RobotoFlex", "Heavy, wide titles and clear small text."},
            {"Google Sans Flex", "GoogleSansFlex", "Round and friendly, for all text."},
            {"Anton", "Anton", "Tall, tight poster titles. Smaller text stays in Roboto Flex."},
            {"Bebas Neue", "BebasNeue", "Slim titles, all in capitals. Smaller text stays in Roboto Flex."},
            {"Bagel Fat One", "BagelFatOne", "Chunky, playful titles. Smaller text stays in Roboto Flex."},
    };
    /** The last one that draws all text. The ones after it have a single weight and width. */
    static final int LAST_TEXT = 1;

    /** Which font draws text of this weight and width: a display font only takes the big titles, which are heavy and wide. */
    static int at(int font, int weight, int width) {
        return font <= LAST_TEXT || weight >= 850 && width >= 118 ? font : 0;
    }
}
