package io.github.schoolmcst.oxygen.ui;

/** The white icons on buttons and tiles, in the order in which tools/icons.py puts them onto their sheets. */
public enum Sign {
	PICKAXE, SLIDERS, GEAR, PLAY, GLOBE, QUIT, CASTLE, PLUS, MINUS, BACK, NEXT, SEARCH, REFRESH, TRASH, FOLDER, CHECK, CROSS, HOME, SHIRT,
	CUBE, AIM, LAMP, SCREEN, SIGNAL, PIN, KEYS, MOUSE, ARMOR, POTION, FOOD, BURST, CHEST, CLOCK, SUN, HOURGLASS, RACK, CHIP, BOOT, CROUCH,
	FLAG, FLAME, RAIN, BRUSH, BOLT, BUBBLES, SPOOL, ANVIL, HAMMER, LAYERS, PUZZLE, PHOTO, SAVE, COPY,
	SPARKLE, BARS, USER, HAT, PAW, COMPASS, GAUGE, STOPWATCH, OUTLINE, CHAT, REACH, HEART, MOON, EYE, LIST, CROWN, CLOUD, BOOK, MAP, SHARE, STAR, FRIENDS,
	SORT, PALETTE, MOTION, DEPTH, LINK, GRID, HIDE, NOTE, MIC;

	/** So many in a row on a sheet. */
	static final int ROW = 8, ROWS = (values().length + ROW - 1) / ROW;
}
