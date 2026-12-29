// What a Minecraft version is played with: OXYGEN, nothing at all, or one of the programs that load mods.

import java.util.Locale;

enum Loader {
    OXYGEN("OXYGEN"), VANILLA("Vanilla"), FABRIC("Fabric"), FORGE("Forge"), NEOFORGE("NeoForge"), QUILT("Quilt");

    /** The ones to choose from. Quilt is only for modpacks that need it. */
    static final Loader[] CHOICE = {OXYGEN, VANILLA, FABRIC, FORGE, NEOFORGE};

    final String label;

    Loader(String label) { this.label = label; }

    /** Its name in the settings, in folders, and in Modrinth's lists. */
    String id() { return name().toLowerCase(Locale.ROOT); }

    /** What mods have to be made for: OXYGEN is a Fabric mod itself. */
    String mods() { return this == OXYGEN ? "fabric" : id(); }

    boolean fabric() { return this == OXYGEN || this == FABRIC || this == QUILT; }

    static Loader of(String id, Loader otherwise) {
        for (Loader l : values()) if (l.id().equals(id)) return l;
        return otherwise;
    }
}
