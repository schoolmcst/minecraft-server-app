// Stand-in for the Paper/Bukkit API, only to compile and test XrayWatch. Not shipped.
package org.bukkit.plugin.messaging;
public interface PluginMessageListener { void onPluginMessageReceived(String channel, org.bukkit.entity.Player player, byte[] message); }
