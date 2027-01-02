// Stand-in for the Paper/Bukkit API, only to compile and test XrayWatch. Not shipped.
package org.bukkit.plugin.messaging;
public interface Messenger {
  void registerOutgoingPluginChannel(org.bukkit.plugin.Plugin p, String channel);
  PluginMessageListenerRegistration registerIncomingPluginChannel(org.bukkit.plugin.Plugin p, String channel, PluginMessageListener l);
}
