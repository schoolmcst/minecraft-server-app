package io.github.schoolmcst.oxygen.ui;

import io.github.schoolmcst.oxygen.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.util.FormattedCharSequence;

/**
 * Smooth letters in the game's own menus: options, world list, controls and those of other mods. Everything they write with the game's
 * usual lettering tool gets another one, which knows the same letters in OXYGEN's hand. What belongs to the world keeps its pixels:
 * inventories, chat, signs, books and all that is on the screen while you play.
 */
public final class Letters {
	private Letters() { }

	private static boolean inside, paused;

	public static boolean on() { return Config.bool("look.letters", true); }

	/** Whether this is one of those menus. */
	public static boolean menu(Object screen) {
		return on() && !(screen instanceof AbstractContainerScreen<?> || screen instanceof ChatScreen || screen instanceof AbstractSignEditScreen || screen instanceof BookEditScreen
				|| screen instanceof BookViewScreen || screen instanceof AdvancementsScreen || screen instanceof DeathScreen || screen instanceof WinScreen);
	}

	/** From here to {@link #leave} a menu is being drawn. */
	public static void enter(Object screen) { inside = menu(screen) || on() && Glass.inside(); }

	/** Stops it for a moment, or lets it go on. Says whether it was stopped before. */
	public static boolean pause(boolean stop) {
		boolean was = paused;
		paused = stop;
		return was;
	}

	public static void leave() { inside = false; }

	public static boolean inside() { return inside; }

	/** The lettering tool to use in place of this one. */
	public static Font of(Font f) { return (inside || Glass.card()) && !paused && f == Minecraft.getInstance().font ? Skin.menus() : f; }

	/** Bold words get letters that were drawn bold. The game would take the thin ones twice, a little apart. */
	public static FormattedCharSequence bold(FormattedCharSequence s) {
		return out -> s.accept((i, style, letter) -> out.accept(i, style.isBold() && style.getFont().equals(FontDescription.DEFAULT) ? style.withBold(false).withFont(Skin.strong()) : style, letter));
	}

	/** Smooth letters have no pixel shadow. */
	public static boolean smooth(Font f) { return f == Skin.menus(); }
}
