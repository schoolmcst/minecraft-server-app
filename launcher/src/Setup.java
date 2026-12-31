// What Play starts: a Minecraft version with or without something that loads mods, or a modpack.

import java.nio.file.Path;

final class Setup {
    final Catalog.Version game;
    final Loader loader;
    final Pack pack; // null for a plain version
    final Jump jump; // where to go once the game is there; null for its main menu

    private Setup(Catalog.Version game, Loader loader, Pack pack, Jump jump) {
        this.game = game;
        this.loader = loader;
        this.pack = pack;
        this.jump = jump;
    }

    Setup(Catalog.Version game, Loader loader, Pack pack) { this(game, loader, pack, null); }

    Setup(Catalog.Version game, Loader loader) { this(game, loader, null, null); }

    /** The same, and then straight to there. */
    Setup to(Jump j) { return new Setup(game, loader, pack, j); }

    /** Its short name for files and lists. */
    String key() { return pack != null ? "pack-" + pack.id : loader == Loader.OXYGEN ? game.id : game.id + "-" + loader.id(); }

    /** The version file that starts it. Vanilla is started from Mojang's own, which can't be told where to go. */
    String file() { return pack == null && loader == Loader.VANILLA && jump == null ? game.id : "oxygen-" + key(); }

    /** What it is called in the Minecraft Launcher's list. No name there may begin like another one, up to the space after it. */
    String entry() { return "OXYGEN " + (pack != null ? pack.plain() : loader == Loader.OXYGEN ? game.id : loader.label + " " + game.id); }

    /** What the button says below "Play". */
    String below() { return pack != null ? pack.name : "Minecraft " + game.id + (loader == Loader.FORGE || loader == Loader.NEOFORGE || loader == Loader.FABRIC ? " with " + loader.label : ""); }

    /** For sentences: "Minecraft 1.20.1", or the name of the pack. */
    String said() { return pack != null ? pack.name : "Minecraft " + game.id; }

    /** Whether worlds, settings and mods are kept apart from the normal ones, because other mods would do harm there. */
    boolean apart() { return pack != null || loader == Loader.FORGE || loader == Loader.NEOFORGE; }

    /** The folder the game runs in. */
    Path place() { return pack != null ? pack.folder : apart() ? Prepare.folder(game.id + "-" + loader.id()) : Kit.MINECRAFT; }

    /** Where mods go; null when there can't be any. */
    Path mods() { return apart() ? place().resolve("mods") : loader == Loader.VANILLA ? null : Prepare.folder(game.id).resolve("mods"); }

    /** The build of Forge, NeoForge or Fabric that it asks for; null for "the newest one". */
    String build() { return pack != null ? pack.build : loader == Loader.FORGE ? game.forge : loader == Loader.NEOFORGE ? game.neo : null; }

    @Override
    public boolean equals(Object o) { return o instanceof Setup s && s.key().equals(key()); }

    @Override
    public int hashCode() { return key().hashCode(); }
}
