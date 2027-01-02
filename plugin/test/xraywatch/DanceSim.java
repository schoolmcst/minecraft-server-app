package xraywatch;
import java.io.*; import java.lang.reflect.Proxy; import java.util.*;
import org.bukkit.*; import org.bukkit.entity.Player; import org.bukkit.event.player.*; import org.bukkit.plugin.messaging.*;

/** Tests dances: who hears about them, walking up later, stopping, leaving, talking too much, nonsense, OXYGEN's name. */
public class DanceSim {
  static int fails = 0;
  static void check(boolean ok, String what) { System.out.println((ok ? "PASS " : "FAIL ") + what); if (!ok) fails++; }

  static World world(String name) {
    return (World) Proxy.newProxyInstance(DanceSim.class.getClassLoader(), new Class<?>[]{World.class}, (p, m, a) -> switch (m.getName()) {
      case "getName", "toString" -> name; case "equals" -> p == a[0]; case "hashCode" -> name.hashCode(); default -> null; });
  }
  static final World W = world("world"), NETHER = world("world_nether");
  static final List<P> online = new ArrayList<>();

  static final class P implements Player {
    final String name; final UUID id = UUID.randomUUID(); final Set<String> listens = new HashSet<>(); final List<String> heard = new ArrayList<>();
    Location loc = new Location(W, 0, 70, 0); GameMode mode = GameMode.SURVIVAL; String brand = "vanilla"; boolean hidden, here = true;
    P(String n, boolean oxygen) { name = n; if (oxygen) { listens.add("oxygen:dance"); listens.add("oxygen:server"); brand = "fabric"; } online.add(this); }
    P at(World w, double x, double z) { loc = new Location(w, x, 70, z); return this; }
    public UUID getUniqueId() { return id; } public GameMode getGameMode() { return mode; } public String getClientBrandName() { return brand; }
    public Location getLocation() { return loc; } public void giveExp(int a) { } public org.bukkit.inventory.PlayerInventory getInventory() { return null; }
    public void sendMessage(String m) { } public boolean isOp() { return false; } public String getName() { return name; }
    public boolean isOnline() { return here; } public boolean canSee(Player p) { return !((P) p).hidden; }
    public Set<String> getListeningPluginChannels() { return Set.copyOf(listens); }
    public void sendPluginMessage(org.bukkit.plugin.Plugin s, String channel, byte[] b) {
      if (!listens.contains(channel)) return; // Paper drops messages nobody listens for
      try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(b))) {
        if (channel.equals("oxygen:server")) { heard.add("server:" + read(in)); return; }
        UUID who = new UUID(in.readLong(), in.readLong()); String n = read(in); int age = in.readInt();
        String from = online.stream().filter(p -> p.id.equals(who)).map(p -> p.name).findFirst().orElse("?");
        heard.add(from + ":" + n + (age > 30 ? "@" + age / 100 * 100 : "")); if (in.read() >= 0) heard.add("LEFTOVER");
      } catch (IOException e) { heard.add("BROKEN " + e); }
    }
    List<String> take() { List<String> l = List.copyOf(heard); heard.clear(); return l; }
  }
  /** Reads a text the way Minecraft does: length in 7-bit groups, then the text. */
  static String read(DataInputStream in) throws IOException {
    int n = 0, s = 0, b; do { b = in.readUnsignedByte(); n |= (b & 127) << s; s += 7; } while (b > 127);
    return new String(in.readNBytes(n), "UTF-8");
  }

  static final Map<String, PluginMessageListener> doors = new HashMap<>();
  static final List<String> out = new ArrayList<>();
  static Server server() {
    return new Server() {
      public org.bukkit.plugin.PluginManager getPluginManager() { return (l, p) -> { }; }
      public Collection<? extends Player> getOnlinePlayers() { return online.stream().filter(p -> p.here).toList(); }
      public Player getPlayer(UUID id) { return online.stream().filter(p -> p.here && p.id.equals(id)).findFirst().orElse(null); }
      public World getWorld(String n) { return W; }
      public Messenger getMessenger() { return new Messenger() {
        public void registerOutgoingPluginChannel(org.bukkit.plugin.Plugin p, String c) { out.add(c); }
        public PluginMessageListenerRegistration registerIncomingPluginChannel(org.bukkit.plugin.Plugin p, String c, PluginMessageListener l) { doors.put(c, l); return null; } }; }
    };
  }
  static void says(P p, String name) { doors.get("oxygen:dance").onPluginMessageReceived("oxygen:dance", p, Dances.write(name)); }

  public static void main(String[] a) throws Exception {
    File dir = new File(System.getProperty("xw.dir")); dir.mkdirs();
    java.nio.file.Files.writeString(new File(dir, "config.properties").toPath(), "voice=2.6.25\ngraves=false\nmap=false\n");
    org.bukkit.plugin.java.JavaPlugin.testServer = server();
    List<String> log = new ArrayList<>();
    java.util.logging.Logger lg = java.util.logging.Logger.getLogger("XrayWatch"); lg.setUseParentHandlers(false);
    lg.addHandler(new java.util.logging.Handler() { public void publish(java.util.logging.LogRecord r) { log.add(r.getMessage()); } public void flush() { } public void close() { } });
    XrayWatch x = new XrayWatch(); x.loadSettingsFor(dir);
    Dances d = x.dances = new Dances(x, x.voice); d.on();
    check(doors.keySet().equals(Set.of("oxygen:dance")) && out.equals(List.of("oxygen:dance", "oxygen:server")), "opens its channels");

    P ann = new P("Ann", true), ben = new P("Ben", true).at(W, 30, 20), cat = new P("Cat", false).at(W, 3, 0), dan = new P("Dan", true).at(W, 300, 0),
        eve = new P("Eve", true).at(NETHER, 1, 1);
    says(ann, "wave");
    check(ben.take().equals(List.of("Ann:wave")), "Ben (OXYGEN, close by) hears that Ann waves");
    check(ann.take().isEmpty(), "Ann isn't told about herself");
    check(cat.take().isEmpty(), "Cat (normal Minecraft) gets nothing");
    check(dan.take().isEmpty() && eve.take().isEmpty(), "too far away or in the Nether: nothing");

    Thread.sleep(260); dan.at(W, 40, 0); d.tick();
    String late = String.join(",", dan.take());
    check(late.matches("Ann:wave@[2-4]00"), "Dan walks up and sees it from where it is by now: " + late);
    check(ben.take().size() == 1, "Ben hears it again too");

    says(ann, "");
    check(ben.take().equals(List.of("Ann:")) && d.dancing.isEmpty(), "Ann stops: everybody is told");
    says(ann, ""); d.tick();
    check(ben.take().isEmpty(), "stopping twice says nothing");

    ann.hidden = true; says(ann, "robot"); check(ben.take().isEmpty(), "a hidden player isn't given away"); ann.hidden = false;
    d.tick(); check(ben.take().equals(List.of("Ann:robot")), "and is seen again once back"); says(ann, "");
    ann.mode = GameMode.SPECTATOR; says(ann, "robot"); check(ben.take().stream().allMatch("Ann:"::equals), "spectators don't dance"); ann.mode = GameMode.SURVIVAL;

    for (String bad : List.of("Wave", "a b", "x".repeat(25), "../etc", "é", "x".repeat(300))) says(ann, bad);
    for (byte[] b : List.of(new byte[0], new byte[]{5, 'a'}, new byte[]{-1, -1, -1, -1, 9}, new byte[]{-128}))
      doors.get("oxygen:dance").onPluginMessageReceived("oxygen:dance", ann, b);
    ben.take(); dan.take(); d.tick();
    check(ben.take().equals(List.of("Ann:robot")), "nonsense changes nothing");

    Thread.sleep(3100); ben.take();
    for (int i = 0; i < 500; i++) says(ann, i % 2 == 0 ? "wave" : "robot");
    int n = ben.take().size();
    check(n >= 10 && n <= 14, "500 messages at once: only " + n + " are passed on");
    d.tick(); check(ben.take().equals(List.of("Ann:robot")), "the last one still counts");
    says(ann, ""); d.tick(); check(d.dancing.isEmpty(), "and stopping counts even then");

    Thread.sleep(1100); says(ben, "party"); ann.take(); ben.here = false; d.onQuit(new PlayerQuitEvent(ben)); d.tick();
    check(ann.take().isEmpty() && d.dancing.isEmpty(), "whoever leaves stops dancing"); ben.here = true;

    d.onListen(new PlayerRegisterChannelEvent(ann, "oxygen:dance")); check(ann.take().isEmpty(), "the hello waits for its own channel");
    d.onListen(new PlayerRegisterChannelEvent(ann, "oxygen:server")); check(ann.take().equals(List.of("server:voice=2.6.25\n")), "the hello says which voice chat is here");

    log.clear(); P fay = new P("Fay", false); fay.brand = "fabric"; P gus = new P("Gus", false); gus.brand = null; P hal = new P("Hal", false); hal.brand = "lunarclient:v3\nFAKE LINE";
    for (P p : List.of(ann, cat, fay, gus, hal)) x.onJoin(new PlayerJoinEvent(p));
    check(log.equals(List.of("CLIENT player=Ann brand=oxygen", "CLIENT player=Cat brand=vanilla", "CLIENT player=Fay brand=fabric", "CLIENT player=Gus brand=unknown",
        "CLIENT player=Hal brand=lunarclient:v3 FAKE LINE")), "names every game right: " + log);
    System.out.println(fails == 0 ? "ALL GOOD" : fails + " FAILED"); System.exit(fails == 0 ? 0 : 1);
  }
}
