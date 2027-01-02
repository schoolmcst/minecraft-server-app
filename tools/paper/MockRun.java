package xraywatch;
import java.io.*; import java.util.*;
import org.bukkit.entity.Player; import org.bukkit.plugin.messaging.*;
import org.mockbukkit.mockbukkit.*; import org.mockbukkit.mockbukkit.entity.PlayerMock;
/** The plugin inside MockBukkit: the real Paper API with a pretend server around it. */
public class MockRun {
  public static void main(String[] a) throws Exception {
    ServerMock server = MockBukkit.mock();
    XrayWatch x = MockBukkit.load(XrayWatch.class);
    System.out.println("enabled " + x.isEnabled() + ", dances " + (x.dances != null) + ", in " + server.getMessenger().getIncomingChannels(x) + ", out " + server.getMessenger().getOutgoingChannels(x));
    PlayerMock ann = server.addPlayer("Ann"), ben = server.addPlayer("Ben");
    for (PlayerMock p : List.of(ann, ben)) try { System.out.println(p.getName() + " listens to " + p.getListeningPluginChannels()); } catch (Throwable t) { System.out.println(p.getName() + " can't tell: " + t); }
    try { server.getMessenger().dispatchIncomingMessage(ann, "oxygen:dance", Dances.write("wave")); System.out.println("dancing after a message: " + x.dances.dancing); } catch (Throwable t) { t.printStackTrace(System.out); }
    try { server.getMessenger().dispatchIncomingMessage(ann, "oxygen:dance", Dances.write("")); System.out.println("after the end: " + x.dances.dancing); } catch (Throwable t) { t.printStackTrace(System.out); }
    for (Object[] m : new Object[][]{{"oxygen:dance", Dances.dance(ann.getUniqueId(), "wave", 1234)}, {"oxygen:server", Dances.write("voice=2.6.25\n")}})
      try { StandardMessenger.validatePluginMessage(server.getMessenger(), x, (String) m[0], (byte[]) m[1]); System.out.println(m[0] + " is a good message, " + ((byte[]) m[1]).length + " bytes"); } catch (Throwable t) { t.printStackTrace(System.out); }
    try { server.getScheduler().performTicks(200); System.out.println("200 ticks went by"); } catch (Throwable t) { t.printStackTrace(System.out); }
    try { MockBukkit.unmock(); } catch (Throwable t) { System.out.println("unmock: " + t); }
  }
}
