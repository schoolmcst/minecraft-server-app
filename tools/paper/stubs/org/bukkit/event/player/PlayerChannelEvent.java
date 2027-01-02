// Stand-in for the Paper/Bukkit API, only to compile and test XrayWatch. Not shipped.
package org.bukkit.event.player;
public abstract class PlayerChannelEvent extends PlayerEvent {
  private final String channel;
  public PlayerChannelEvent(org.bukkit.entity.Player p, String channel) { super(p); this.channel = channel; }
  public final String getChannel() { return channel; }
}
