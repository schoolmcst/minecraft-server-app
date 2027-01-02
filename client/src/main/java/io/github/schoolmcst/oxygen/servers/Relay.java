package io.github.schoolmcst.oxygen.servers;

import io.github.schoolmcst.oxygen.Oxygen;
import io.github.schoolmcst.oxygen.cosmetics.Dance;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ClientboundPlayChannelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * What OXYGEN games tell each other through the server they are on. Minecraft itself knows no dances, so a game says which one it does, and the server passes that on to the other
 * OXYGEN games around. The owner's Minecraft Server app does it on their server (Dances.java in its plugin, which writes the very same), and this class does it in worlds of your own.
 * Other servers don't listen for it, and then nothing is sent at all.
 */
public final class Relay {
	private Relay() { }

	/** From a game: what its player does, or an empty text when it is over. */
	public record Mine(String dance) implements CustomPacketPayload {
		public static final Type<Mine> TYPE = new Type<>(Oxygen.id("dance"));
		public static final StreamCodec<FriendlyByteBuf, Mine> CODEC = StreamCodec.of((b, m) -> b.writeUtf(m.dance), b -> rest(b, new Mine(b.readUtf())));

		@Override
		public Type<Mine> type() { return TYPE; }
	}

	/** From the server: what somebody does, and since how many milliseconds. */
	public record Theirs(UUID who, String dance, int age) implements CustomPacketPayload {
		public static final Type<Theirs> TYPE = new Type<>(Oxygen.id("dance"));
		public static final StreamCodec<FriendlyByteBuf, Theirs> CODEC = StreamCodec.of((b, m) -> {
			b.writeUUID(m.who);
			b.writeUtf(m.dance);
			b.writeInt(m.age);
		}, b -> rest(b, new Theirs(b.readUUID(), b.readUtf(), b.readInt())));

		@Override
		public Type<Theirs> type() { return TYPE; }
	}

	/** From the server, once: what it has. Lines like {@code voice=2.6.25}. */
	public record Hello(String text) implements CustomPacketPayload {
		public static final Type<Hello> TYPE = new Type<>(Oxygen.id("server"));
		public static final StreamCodec<FriendlyByteBuf, Hello> CODEC = StreamCodec.of((b, m) -> b.writeUtf(m.text), b -> rest(b, new Hello(b.readUtf())));

		@Override
		public Type<Hello> type() { return TYPE; }
	}

	/** A later version may say more than this one understands. */
	private static <T> T rest(FriendlyByteBuf b, T read) {
		b.skipBytes(b.readableBytes());
		return read;
	}

	public static void open() {
		PayloadTypeRegistry.serverboundPlay().register(Mine.TYPE, Mine.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Theirs.TYPE, Theirs.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Hello.TYPE, Hello.CODEC);

		ClientPlayNetworking.registerGlobalReceiver(Theirs.TYPE, (m, c) -> Oxygen.guard("Dancing friends", () -> Dance.heard(m.who, m.dance, m.age)));
		ClientPlayNetworking.registerGlobalReceiver(Hello.TYPE, (m, c) -> Oxygen.guard("Hello", () -> Talk.hello(m.text)));

		// A world of your own, with friends in it. All of this is on the world's thread.
		ServerPlayNetworking.registerGlobalReceiver(Mine.TYPE, (m, c) -> Oxygen.guard("Dances", () -> take(c.player(), m.dance)));
		ServerTickEvents.END_SERVER_TICK.register(s -> { if (!DOING.isEmpty() && s.getTickCount() % AGAIN == 0) Oxygen.guard("Dances", () -> again(s)); });
		ServerPlayConnectionEvents.DISCONNECT.register((l, s) -> DOING.remove(l.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> DOING.clear());
		ClientboundPlayChannelEvents.REGISTER.register((l, sender, s, channels) -> {
			if (channels.contains(Hello.TYPE.id()) && !Talk.version().isEmpty()) ServerPlayNetworking.send(l.player, new Hello("voice=" + Talk.version() + "\n"));
		});
	}

	/** Whether the server you are on passes dances on. */
	public static boolean works() { return Oxygen.mc().getConnection() != null && ClientPlayNetworking.canSend(Mine.TYPE); }

	// ---------------------------------------------------------------- in a world of your own

	private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,24}");
	/** How far away it is still passed on, and after how many ticks it is said again: who walks up later sees it too. */
	private static final double REACH = 96;
	private static final int AGAIN = 40;

	private record Doing(String dance, long since) { }

	private static final Map<UUID, Doing> DOING = new HashMap<>();

	private static void take(ServerPlayer p, String dance) {
		if (!dance.isEmpty() && !NAME.matcher(dance).matches()) return;
		Doing d = new Doing(dance, System.currentTimeMillis());
		if (!dance.isEmpty()) DOING.put(p.getUUID(), d);
		else if (DOING.remove(p.getUUID()) == null) return;
		pass(p, d);
	}

	private static void pass(ServerPlayer p, Doing d) {
		if (p.isSpectator()) return;
		Theirs m = null;
		for (ServerPlayer o : p.level().getServer().getPlayerList().getPlayers()) {
			if (o == p || o.level() != p.level() || o.distanceToSqr(p) > REACH * REACH || !ServerPlayNetworking.canSend(o, Theirs.TYPE)) continue;
			if (m == null) m = new Theirs(p.getUUID(), d.dance, (int) Math.clamp(System.currentTimeMillis() - d.since, 0, Integer.MAX_VALUE));
			ServerPlayNetworking.send(o, m);
		}
	}

	private static void again(MinecraftServer s) {
		for (Iterator<Map.Entry<UUID, Doing>> i = DOING.entrySet().iterator(); i.hasNext(); ) {
			Map.Entry<UUID, Doing> e = i.next();
			ServerPlayer p = s.getPlayerList().getPlayer(e.getKey());
			if (p == null) i.remove();
			else pass(p, e.getValue());
		}
	}
}
