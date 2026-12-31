// Minecraft's own file format: worlds (packed) and the list of servers (not packed). Everything keeps its kind, so that a file can be
// written back with one thing changed and the rest as it was.

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

final class Nbt {
    private Nbt() { }

    /** A list, and which kind of thing is in it: Minecraft writes that down, also for an empty one. */
    static final class Row extends ArrayList<Object> {
        final int kind;

        Row(int kind) { this.kind = kind; }
    }

    static Map<String, Object> read(Path f) throws IOException {
        try (BufferedInputStream b = new BufferedInputStream(Files.newInputStream(f))) {
            b.mark(4);
            boolean packed = b.read() == 0x1f && b.read() == 0x8b;
            b.reset();
            DataInputStream in = new DataInputStream(packed ? new BufferedInputStream(new GZIPInputStream(b)) : b);
            if (in.readByte() != 10) throw new IOException("not one of Minecraft's files");
            in.readUTF();
            return compound(in, 0);
        }
    }

    private static Map<String, Object> compound(DataInputStream in, int deep) throws IOException {
        if (deep > 512) throw new IOException("too deep");
        Map<String, Object> m = new LinkedHashMap<>();
        for (int t; (t = in.readByte()) != 0; ) {
            String n = in.readUTF();
            m.put(n, value(in, t, deep + 1));
        }
        return m;
    }

    private static Object value(DataInputStream in, int kind, int deep) throws IOException {
        return switch (kind) {
            case 1 -> in.readByte();
            case 2 -> in.readShort();
            case 3 -> in.readInt();
            case 4 -> in.readLong();
            case 5 -> in.readFloat();
            case 6 -> in.readDouble();
            case 7 -> bytes(in, in.readInt());
            case 8 -> in.readUTF();
            case 9 -> {
                Row r = new Row(in.readByte());
                int n = in.readInt();
                if (n > 0 && r.kind == 0) throw new IOException("a list of nothing");
                for (int i = 0; i < n; i++) r.add(value(in, r.kind, deep + 1));
                yield r;
            }
            case 10 -> compound(in, deep);
            case 11 -> {
                int[] a = new int[room(in.readInt())];
                for (int i = 0; i < a.length; i++) a[i] = in.readInt();
                yield a;
            }
            case 12 -> {
                long[] a = new long[room(in.readInt())];
                for (int i = 0; i < a.length; i++) a[i] = in.readLong();
                yield a;
            }
            default -> throw new IOException("unknown kind " + kind);
        };
    }

    /** No file of these is that large; a damaged one could say so. */
    private static int room(int n) throws IOException {
        if (n < 0 || n > 1 << 22) throw new IOException("a list of " + n);
        return n;
    }

    private static byte[] bytes(DataInputStream in, int n) throws IOException {
        byte[] b = in.readNBytes(room(n));
        if (b.length < n) throw new EOFException();
        return b;
    }

    // ------------------------------------------------------------------ writing

    /** First next to it, then in its place, so that there is always a whole file. */
    static void write(Path f, Map<String, Object> root, boolean packed) throws IOException {
        Path tmp = f.resolveSibling(f.getFileName() + ".oxygen.tmp");
        Files.createDirectories(f.toAbsolutePath().getParent());
        try (DataOutputStream out = new DataOutputStream(packed ? new GZIPOutputStream(Files.newOutputStream(tmp)) : new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            out.writeByte(10);
            out.writeUTF("");
            compound(out, root);
        }
        Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
    }

    private static int kind(Object v) throws IOException {
        return switch (v) {
            case Byte b -> 1;
            case Short s -> 2;
            case Integer i -> 3;
            case Long l -> 4;
            case Float x -> 5;
            case Double d -> 6;
            case byte[] b -> 7;
            case String s -> 8;
            case Row r -> 9;
            case Map<?, ?> m -> 10;
            case int[] a -> 11;
            case long[] a -> 12;
            default -> throw new IOException("can't write " + v.getClass());
        };
    }

    private static void compound(DataOutputStream out, Map<?, ?> m) throws IOException {
        for (Map.Entry<?, ?> e : m.entrySet()) {
            out.writeByte(kind(e.getValue()));
            out.writeUTF(e.getKey().toString());
            value(out, e.getValue());
        }
        out.writeByte(0);
    }

    private static void value(DataOutputStream out, Object v) throws IOException {
        switch (v) {
            case Byte b -> out.writeByte(b);
            case Short s -> out.writeShort(s);
            case Integer i -> out.writeInt(i);
            case Long l -> out.writeLong(l);
            case Float x -> out.writeFloat(x);
            case Double d -> out.writeDouble(d);
            case byte[] b -> {
                out.writeInt(b.length);
                out.write(b);
            }
            case String s -> out.writeUTF(s);
            case Row r -> {
                out.writeByte(r.isEmpty() ? r.kind : kind(r.get(0)));
                out.writeInt(r.size());
                for (Object o : r) value(out, o);
            }
            case Map<?, ?> m -> compound(out, m);
            case int[] a -> {
                out.writeInt(a.length);
                for (int i : a) out.writeInt(i);
            }
            case long[] a -> {
                out.writeInt(a.length);
                for (long l : a) out.writeLong(l);
            }
            default -> throw new IOException("can't write " + v.getClass());
        }
    }
}
