package io.github.schoolmcst.oxygen.features;

import io.github.schoolmcst.oxygen.Config;
import io.github.schoolmcst.oxygen.ui.Sign;
import net.minecraft.client.Minecraft;

import java.util.List;

/** Something the player can switch on in the client menu. Everything starts switched off. */
public class Feature {
	public enum Group {
		SCREEN("On screen"), PLAY("Playing"), VIEW("View");

		public final String label;

		Group(String label) { this.label = label; }
	}

	public final String id, name, blurb;
	public final Group group;
	public final Sign sign;
	private List<Option> options = List.of();

	public Feature(String id, Sign sign, Group group, String name, String blurb) {
		this.id = id;
		this.sign = sign;
		this.group = group;
		this.name = name;
		this.blurb = blurb;
	}

	public Feature with(Option... o) {
		options = List.of(o);
		return this;
	}

	public List<Option> options() { return options; }

	public boolean on() { return Config.bool("f." + id, false); }

	public final void set(boolean on) {
		if (on == on()) return;
		Config.set("f." + id, on);
		changed(on);
	}

	protected String key(String name) { return "f." + id + "." + name; }

	protected void changed(boolean on) { }

	/** Every game tick while switched on. */
	public void tick(Minecraft mc) { }
}
