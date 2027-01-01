// All screenshots, no matter with which version or modpack they were taken.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.stream.Stream;
import javax.swing.*;

final class PhotoPage extends Page {
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.ENGLISH);

    private record Photo(Path file, long taken, String from) { }

    private final Look.Btn folder = new Look.Btn("Open folder", Look.Icon.FOLDER, false, () -> open(Kit.MINECRAFT.resolve("screenshots")));
    private final EditPage edit;
    private Window over;
    private String note = "";

    private final Grid<Photo> list = new Grid<>("Screenshots", 150) {
        @Override
        String name(Photo i) { return i.file.getFileName().toString(); }

        @Override
        void press(Photo i, Point at, double w) {
            if (w > 0 && at.y < 44 && at.x > w - 44) delete(i);
            else if (w > 0 && at.y < 44 && at.x > w - 80) copy(i);
            else if (w > 0 && at.y < 44 && at.x > w - 116) edit.open(over, i.file, i.taken);
            else open(i.file);
        }

        @Override
        void tile(Look.Pen p, Photo i, double w, double h, Point at, boolean keys) {
            p.round(0, 0, w, h, 15, Look.white(17));
            BufferedImage b = Pictures.get(i.file.toString(), p.atX(w), p.atY(h), 15 * p.k, this::repaint);
            if (b != null) p.g.drawImage(b, 0, 0, null);
            else p.icon(Look.Icon.PHOTO, w / 2, h / 2, 26, Look.white(90));
            p.ring(0, 0, w, h, 15, 1, Look.white(at != null ? 190 : 50));
            if (keys) p.ring(0, 0, w, h, 15, 2, Look.white(230));
            if (at == null) return;
            p.round(8, h - 32, Math.min(w - 16, p.wide(Look.MEDIUM, 12f, label(i)) + 20), 24, 12, Look.night(190));
            p.text(p.trim(label(i), Look.MEDIUM, 12f, w - 36), Look.MEDIUM, 12f, 18, h - 16, Look.TEXT, 0);
            for (int x : new int[]{26, 62, 98}) p.round(w - x - 15, 11, 30, 30, 15, Look.night(170));
            p.dot(Look.Icon.TRASH, w - 26, 26, at, false);
            p.dot(Look.Icon.COPY, w - 62, 26, at, false);
            p.dot(Look.Icon.BRUSH, w - 98, 26, at, false);
        }
    };

    PhotoPage(Look.Air air, Runnable closed) {
        super(air, "Screenshots", closed);
        edit = new EditPage(air, () -> open(over));
        for (JComponent c : List.of(folder, list.scroll)) add(c);
    }

    void open(Window over) {
        this.over = over;
        look();
        show(over);
    }

    @Override
    JComponent first() { return list; }

    @Override
    void arrange(Rectangle r) {
        Dimension d = folder.getPreferredSize();
        folder.setBounds(close.getX() - 12 - d.width, r.y + 19, d.width, d.height);
        list.place(r.x + PAD, r.y + 76, r.width - 2 * PAD, r.height - 77, 240);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        p.along(r.x + 1, r.y + 75, r.width - 2, Look.white(26));
        if (list.model.isEmpty()) p.lines(note, Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + 160, 460, 22, 5, Look.white(195), 0.5);
    }

    private static String label(Photo i) { return DAY.format(Instant.ofEpochMilli(i.taken).atZone(ZoneId.systemDefault())) + (i.from == null ? "" : "  ·  " + i.from); }

    /** The folders the game takes pictures into, and what they belong to. */
    static Map<Path, String> places() {
        Map<Path, String> out = new LinkedHashMap<>();
        out.put(Kit.MINECRAFT, null);
        for (Path home : List.of(Prepare.folder("."), Kit.MINECRAFT.resolve("oxygen-worlds"))) {
            try (Stream<Path> s = Files.list(home)) {
                s.filter(Files::isDirectory).forEach(p -> out.put(p, p.getFileName().toString().replace("-neoforge", " NeoForge").replace("-forge", " Forge")));
            } catch (IOException ignored) { }
        }
        for (Pack p : Pack.all()) out.put(p.folder, p.name);
        return out;
    }

    private static List<Photo> all() {
        List<Photo> out = new ArrayList<>();
        places().forEach((p, from) -> {
            try (Stream<Path> s = Files.list(p.resolve("screenshots"))) {
                for (Path f : s.filter(x -> x.toString().endsWith(".png")).toList()) out.add(new Photo(f, Files.getLastModifiedTime(f).toMillis(), from));
            } catch (IOException ignored) { }
        });
        out.sort(Comparator.comparingLong((Photo i) -> -i.taken));
        return out;
    }

    static int count() { return all().size(); }

    private void look() {
        note = "No screenshots yet. Press F2 in the game to take one, or F8 for the photo mode.";
        list.fill(all(), null);
        repaint();
    }

    private void open(Path p) {
        try {
            if (!Files.exists(p)) Files.createDirectories(p);
            Desktop.getDesktop().open(p.toFile());
        } catch (IOException | RuntimeException ignored) { }
    }

    private void copy(Photo i) {
        try {
            copy(javax.imageio.ImageIO.read(i.file.toFile()));
        } catch (IOException ignored) { }
    }

    /** Puts a picture into the clipboard, to paste it into a chat. Returns whether that worked. */
    static boolean copy(BufferedImage b) {
        try {
            BufferedImage flat = new BufferedImage(b.getWidth(), b.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = flat.createGraphics();
            g.drawImage(b, 0, 0, null);
            g.dispose();
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new java.awt.datatransfer.Transferable() {
                @Override
                public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() { return new java.awt.datatransfer.DataFlavor[]{java.awt.datatransfer.DataFlavor.imageFlavor}; }

                @Override
                public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) { return f.equals(java.awt.datatransfer.DataFlavor.imageFlavor); }

                @Override
                public Object getTransferData(java.awt.datatransfer.DataFlavor f) { return flat; }
            }, null);
            return true;
        } catch (RuntimeException e) { // another program is using the clipboard
            return false;
        }
    }

    private void delete(Photo i) {
        if (!Look.ask((Frame) SwingUtilities.getWindowAncestor(this), "Delete this screenshot?\nIt goes to the recycle bin.", "Delete", "Keep it", true)) return;
        try {
            Desktop.getDesktop().moveToTrash(i.file.toFile());
        } catch (RuntimeException ignored) { }
        look();
    }
}
