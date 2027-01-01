import java.io.IOException;
import java.util.*;

// The best mods, picked by hand. They only change what you see, hear and hold, so they work in every world and on every server. The large words say what you
// get, the small ones what the mod is called. "[look] [best]" in a commit message starts the game with all of them at once and takes pictures.
final class Best {
    private Best() { }

    record Pick(String id, String words, String name) { }

    /** Some that go well together, for one click. The picture is one of ours. */
    record Bundle(String words, String picture, List<String> ids) { }

    static final List<Pick> PICKS = List.of(
            new Pick("yBW8D80W", "Light in your hand", "LambDynamicLights"),
            new Pick("9eGKb6K1", "Talk to players near you", "Voice Chat, if the server has it"),
            new Pick("uCdwusMi", "See much, much further", "Distant Horizons"),
            new Pick("nrikgvxm", "Storms you can feel", "Particle Rain"),
            new Pick("qyVF9oeo", "Caves really echo", "Sound Physics Remastered"),
            new Pick("nvQzSEkH", "Says what you look at", "Jade"),
            new Pick("u6dRKJwZ", "Look up every recipe", "Just Enough Items"),
            new Pick("MPCX6s5C", "See friends eat and row", "Not Enough Animations"),
            new Pick("4das1Fjq", "Film your own game", "Flashback"),
            new Pick("H5XMjpHi", "See your own body", "First-person Model"),
            new Pick("fM515JnW", "Birds, wind and waves", "AmbientSounds"),
            new Pick("WhbRG4iK", "Leaves drift down", "Falling Leaves"),
            new Pick("1bokaNcj", "A map in the corner", "Xaero's Minimap, not on every server"),
            new Pick("NcUtCpym", "Your world as a map", "Xaero's World Map"),
            new Pick("6FtRfnLg", "Fly like a plane", "Do a Barrel Roll"),
            new Pick("rcTfTZr3", "Steps that fit the floor", "Presence Footsteps"),
            new Pick("4q8UOK1d", "Fireflies and splashes", "Subtle Effects"),
            new Pick("Xy8aRQKS", "Blocks fall apart", "Physics Mod"),
            new Pick("AP8rDDLS", "Hands that feel alive", "Hold My Items"),
            new Pick("1IjD5062", "Glass without edges", "Continuity"),
            new Pick("UVtY3ZAC", "What enchantments do", "Enchantment Descriptions"),
            new Pick("rI0hvYcd", "Sparks and feathers", "Visuality"),
            new Pick("ydZic5r4", "Items glide into place", "Smooth Swapping"),
            new Pick("gPCdW0Wr", "Bubbles rise and pop", "Make Bubbles Pop"),
            new Pick("bEpr0Arc", "Build from a blueprint", "Litematica"),
            new Pick("2M01OLQq", "Look into a shulker box", "Shulker Box Tooltip"),
            new Pick("DOUdJVEm", "Play with a controller", "Controlify"));

    static final List<Bundle> BUNDLES = List.of(
            new Bundle("Beautiful world", "world", List.of("yBW8D80W", "nrikgvxm", "WhbRG4iK", "rI0hvYcd", "gPCdW0Wr")),
            new Bundle("Hear everything", "sound", List.of("qyVF9oeo", "fM515JnW", "rcTfTZr3")),
            new Bundle("Know everything", "know", List.of("nvQzSEkH", "u6dRKJwZ", "UVtY3ZAC", "2M01OLQq", "NcUtCpym")));

    /** Those that there are for this loader and this Minecraft. */
    static Map<String, Modrinth.Hit> there(Setup s) throws IOException, InterruptedException {
        Map<String, Modrinth.Hit> out = new HashMap<>();
        for (Modrinth.Hit h : Modrinth.these(PICKS.stream().map(Pick::id).toList(), s.loader, s.game.id)) out.put(h.id(), h);
        return out;
    }
}
