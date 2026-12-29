package io.github.schoolmcst.oxygen.ui;

/** The white pictures on buttons, in the order in which tools/signs.py puts them onto their sheet. */
public enum Sign {
	SWORD(20), AXE(20), PICKAXE(20), CAPE(20), SHOVEL(20), FRIENDS, SLIDERS, GEAR, PLAY, GLOBE, QUIT, CASTLE, PLUS, BACK, NEXT, SEARCH, REFRESH, TRASH,
	PENCIL, FOLDER, CHECK, CROSS, STAR, HOME, SHIRT, CUBE, EYE, CROSS_AIM, DOWN, NEWS, WRENCH, LAMP, GAUGE, SIGNAL, PIN, KEYS, MOUSE, ARMOR, POTION,
	FOOD, BURST, CHEST, CLOCK, SUN, HOURGLASS, RACK, CHIP, BOOT, CROUCH, FLAG, FLAME, RAIN, BRUSH, DOTS, MINUS;

	/** The sheet has fields of this size, so many in a row. */
	static final int FIELD = 24, ROW = 8, ROWS = (values().length + ROW - 1) / ROW;

	/** How many squares it is wide and high. */
	final int size;

	Sign() { this(12); }

	Sign(int size) { this.size = size; }
}
