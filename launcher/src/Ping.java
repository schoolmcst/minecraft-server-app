// Asks a server what Minecraft asks for its list, too: whether it is there, who is playing, and which version it wants. Needs no account.

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

final class Ping {
    private Ping() { }

    static final int USUAL = 25565;

    /** An address as it is typed into Minecraft: a name with or without a port. */
    record Place(String host, int port) {
        static Place of(String address) {
            String a = address.trim();
            int to = a.startsWith("[") ? a.indexOf(']') : -1; // [::1]:25565
            String host = to > 0 ? a.substring(1, to) : a, rest = to > 0 ? a.substring(to + 1) : "";
            if (to < 0 && a.indexOf(':') >= 0 && a.indexOf(':') == a.lastIndexOf(':')) {
                host = a.substring(0, a.indexOf(':'));
                rest = a.substring(a.indexOf(':'));
            }
            int port = USUAL;
            if (rest.matches(":\\d{1,5}") && Integer.parseInt(rest.substring(1)) <= 65535) port = Integer.parseInt(rest.substring(1));
            return new Place(host, port);
        }

        boolean number() { return host.matches("[\\d.]+") || host.contains(":"); }
    }

    /** {@code protocol} is the number of the Minecraft version it wants, {@code said} what the server says about itself, {@code icon} its picture as Base64. */
    record Status(int online, int max, List<String> names, String version, int protocol, String said, String icon, int ms, boolean modded) { }

    /** {@code protocol} is the number of the version somebody wants to join with, or -1. A server that lets many versions in answers with the same one then. */
    static Status ask(String address, int protocol) throws IOException {
        Place p = Place.of(address), at = p;
        if (p.port == USUAL && !p.number() && p.host.contains(".")) {
            Place other = service("_minecraft._tcp." + p.host);
            if (other != null) at = other;
        }
        try (Socket s = new Socket()) {
            s.setTcpNoDelay(true);
            s.setSoTimeout(5000);
            s.connect(new InetSocketAddress(ascii(at.host), at.port), 4000);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            OutputStream out = s.getOutputStream();
            ByteArrayOutputStream hello = new ByteArrayOutputStream();
            number(hello, 0);
            number(hello, protocol);
            byte[] name = ascii(p.host).getBytes(StandardCharsets.UTF_8); // the address that was typed: some servers tell by it where to send somebody
            number(hello, name.length);
            hello.write(name);
            hello.write(at.port >> 8);
            hello.write(at.port);
            number(hello, 1);
            packet(out, hello.toByteArray());
            packet(out, new byte[]{0});
            int n = number(in);
            if (n < 3 || n > 1 << 22 || number(in) != 0) throw new IOException("a strange answer");
            byte[] b = in.readNBytes(Math.min(number(in), 1 << 22));
            Object j = Kit.Json.parse(new String(b, StandardCharsets.UTF_8));
            int ms = -1;
            try { // how long an answer takes
                ByteArrayOutputStream q = new ByteArrayOutputStream();
                number(q, 1);
                long mark = System.nanoTime();
                q.write(java.nio.ByteBuffer.allocate(8).putLong(mark).array());
                packet(out, q.toByteArray());
                number(in);
                if (number(in) == 1 && in.readLong() == mark) ms = (int) ((System.nanoTime() - mark) / 1_000_000);
            } catch (IOException ignored) { } // some hang up after the first answer
            List<String> names = new ArrayList<>();
            for (Object o : Kit.Json.list(j, "players", "sample")) {
                String who = Kit.Json.str(o, "name");
                if (who != null && who.matches("[.*+]?\\w{2,20}") && !who.equals("Anonymous") && !"00000000-0000-0000-0000-000000000000".equals(Kit.Json.str(o, "id"))) names.add(who.replaceFirst("^[.*+]", ""));
            }
            String icon = Kit.Json.str(j, "favicon");
            return new Status(whole(Kit.Json.get(j, "players", "online"), 0), whole(Kit.Json.get(j, "players", "max"), 0), names, Objects.requireNonNullElse(Kit.Json.str(j, "version", "name"), ""),
                    whole(Kit.Json.get(j, "version", "protocol"), -1), plain(Kit.Json.get(j, "description")), icon != null && icon.startsWith("data:image/png;base64,") ? icon.substring(22).replaceAll("\\s", "") : null, ms,
                    Kit.Json.get(j, "forgeData") != null || Kit.Json.get(j, "modinfo") != null || Boolean.TRUE.equals(Kit.Json.get(j, "isModded")));
        } catch (RuntimeException e) {
            throw new IOException(e);
        }
    }

    private static int whole(Object o, int otherwise) { return o instanceof Number n ? n.intValue() : otherwise; }

    private static String ascii(String host) {
        try {
            return IDN.toASCII(host);
        } catch (IllegalArgumentException e) {
            return host;
        }
    }

    /** What a server says about itself, without colors and in one line. */
    private static String plain(Object o) {
        StringBuilder b = new StringBuilder();
        flat(o, b);
        return b.toString().replaceAll("§.", "").replaceAll("\\s+", " ").trim();
    }

    private static void flat(Object o, StringBuilder b) {
        if (o instanceof String s) b.append(s);
        else if (o instanceof List<?> l) l.forEach(x -> flat(x, b));
        else if (o instanceof Map<?, ?> m) {
            flat(m.get("text"), b);
            flat(m.get("extra"), b);
        }
    }

    // ------------------------------------------------------------------ Minecraft's way of sending things

    private static void number(ByteArrayOutputStream out, int v) {
        while ((v & ~0x7f) != 0) {
            out.write(v & 0x7f | 0x80);
            v >>>= 7;
        }
        out.write(v);
    }

    private static int number(DataInputStream in) throws IOException {
        int v = 0;
        for (int i = 0; i < 5; i++) {
            int b = in.readUnsignedByte();
            v |= (b & 0x7f) << 7 * i;
            if ((b & 0x80) == 0) return v;
        }
        throw new IOException("a strange number");
    }

    private static void packet(OutputStream out, byte[] b) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        number(all, b.length);
        all.write(b);
        out.write(all.toByteArray());
        out.flush();
    }

    // ------------------------------------------------------------------ where a server really is

    private static final Map<String, Optional<Place>> KNOWN = Collections.synchronizedMap(new HashMap<>());

    /** Many servers have a short name that only says where they are (an "SRV record"; the addresses of playit.gg are like that). Null when there is none. */
    static Place service(String name) {
        return KNOWN.computeIfAbsent(name, n -> {
            try {
                String s = Sys.able() ? Sys.service(n) : asked(n);
                return s == null ? Optional.empty() : Optional.of(Place.of(s));
            } catch (IOException e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    /** Without Windows' help: one question to the name server that this computer uses. */
    private static String asked(String name) throws IOException {
        String server = null;
        for (String l : Files.readAllLines(Path.of("/etc/resolv.conf"))) if (server == null && l.trim().startsWith("nameserver")) server = l.trim().split("\\s+")[1];
        if (server == null) return null;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        DataOutputStream q = new DataOutputStream(b);
        int id = new Random().nextInt(65536);
        for (int v : new int[]{id, 0x0100, 1, 0, 0, 0}) q.writeShort(v);
        for (String part : ascii(name).split("\\.")) {
            q.writeByte(part.length());
            q.writeBytes(part);
        }
        q.writeByte(0);
        q.writeShort(33);
        q.writeShort(1);
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(2000);
            s.send(new DatagramPacket(b.toByteArray(), b.size(), InetAddress.getByName(server), 53));
            DatagramPacket a = new DatagramPacket(new byte[1500], 1500);
            s.receive(a);
            return service(a.getData(), a.getLength(), id);
        }
    }

    /** Reads the first place out of such an answer. */
    static String service(byte[] a, int length, int id) throws IOException {
        java.nio.ByteBuffer r = java.nio.ByteBuffer.wrap(a, 0, length);
        try {
            if ((r.getShort() & 0xffff) != id) return null;
            r.getShort();
            int questions = r.getShort(), answers = r.getShort();
            r.position(12);
            for (int i = 0; i < questions; i++) {
                name(r);
                r.position(r.position() + 4);
            }
            for (int i = 0; i < answers; i++) {
                name(r);
                int kind = r.getShort(), end;
                r.position(r.position() + 6);
                end = (r.getShort() & 0xffff) + r.position();
                if (kind == 33) {
                    r.position(r.position() + 4);
                    int port = r.getShort() & 0xffff;
                    return name(r) + ":" + port;
                }
                r.position(end);
            }
            return null;
        } catch (RuntimeException e) { // cut off in the middle
            throw new IOException(e);
        }
    }

    private static String name(java.nio.ByteBuffer r) {
        StringBuilder b = new StringBuilder();
        int back = -1;
        for (int i = 0; i < 128; i++) {
            int n = r.get() & 0xff;
            if (n == 0) break;
            if (n >= 0xc0) { // the rest of it was in this answer before
                int at = (n & 0x3f) << 8 | r.get() & 0xff;
                if (back < 0) back = r.position();
                r.position(at);
                continue;
            }
            if (!b.isEmpty()) b.append('.');
            for (int j = 0; j < n; j++) b.append((char) (r.get() & 0xff));
        }
        if (back >= 0) r.position(back);
        return b.toString();
    }
}
