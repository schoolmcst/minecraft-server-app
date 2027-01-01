package io.github.schoolmcst.oxygen.test;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Somebody far away: says the first words that Minecraft says to a server, to see whether the address really leads into the world and who gets in. */
final class Stranger {
	private Stranger() { }

	/** What the list of servers would show about it. */
	static CompletableFuture<String> look(String host, int version) { return say(host, version, 1, o -> { }); }

	/** Tries to come in under this name. The answer is the reason why not, or a number: 1 wants to see the Microsoft account, 2 and 3 mean come in. */
	static CompletableFuture<String> come(String host, int version, String name, UUID id) {
		return say(host, version, 2, o -> {
			text(o, name);
			o.writeLong(id.getMostSignificantBits());
			o.writeLong(id.getLeastSignificantBits());
		});
	}

	private interface Words { void to(DataOutputStream o) throws IOException; }

	private static CompletableFuture<String> say(String host, int version, int why, Words words) {
		return CompletableFuture.supplyAsync(() -> {
			try (Socket s = new Socket()) {
				s.connect(new InetSocketAddress(host, 25565), 15_000);
				s.setSoTimeout(20_000);
				DataOutputStream out = new DataOutputStream(s.getOutputStream());
				packet(out, o -> {
					number(o, version);
					text(o, host);
					o.writeShort(25565);
					number(o, why);
				});
				packet(out, words);
				DataInputStream in = new DataInputStream(s.getInputStream());
				number(in); // how long it is
				int kind = number(in);
				if (kind != 0) return String.valueOf(kind);
				return new String(in.readNBytes(number(in)), StandardCharsets.UTF_8);
			} catch (IOException e) {
				return "failed: " + e;
			}
		});
	}

	private static void packet(DataOutputStream out, Words words) throws IOException {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		DataOutputStream o = new DataOutputStream(b);
		number(o, 0); // the first kind of packet, in both cases
		words.to(o);
		number(out, b.size());
		b.writeTo(out);
		out.flush();
	}

	private static void text(DataOutputStream o, String s) throws IOException {
		byte[] b = s.getBytes(StandardCharsets.UTF_8);
		number(o, b.length);
		o.write(b);
	}

	private static void number(DataOutputStream o, int n) throws IOException {
		for (; (n & ~0x7F) != 0; n >>>= 7) o.writeByte(n & 0x7F | 0x80);
		o.writeByte(n);
	}

	private static int number(DataInputStream in) throws IOException {
		int n = 0;
		for (int shift = 0; ; shift += 7) {
			int b = in.readUnsignedByte();
			n |= (b & 0x7F) << shift;
			if ((b & 0x80) == 0) return n;
		}
	}
}
