// A screenshot with a look, a frame and another shape. The darkroom is the one that the photo mode in the game uses, too. What comes out of
// it is a new picture next to the old one, which stays as it is.

import io.github.schoolmcst.oxygen.photo.Darkroom;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import javax.imageio.ImageIO;
import javax.swing.*;

final class EditPage extends Page {
    private static final int TOP = 74, ROW = 92, LOW = ROW + 124;

    private final Tabs tabs = new Tabs(List.of("Look", "Frame", "Shape"), this::tab);
    private final Search words = new Search(Look.Icon.BRUSH, "Write something", this::again, this::close);
    private final Look.Btn copy = new Look.Btn("Copy picture", Look.Icon.COPY, false, this::copy), save = new Look.Btn("Save picture", Look.Icon.SAVE, false, this::save);
    private final List<Thumb> looks = new ArrayList<>(), frames = new ArrayList<>(), cuts = new ArrayList<>();

    private Path file;
    private LocalDate day = LocalDate.now();
    private BufferedImage raw, shown;
    private Darkroom.Tone tone = Darkroom.Tone.PLAIN;
    private Darkroom.Frame frame = Darkroom.Frame.NONE;
    private Darkroom.Cut cut = Darkroom.Cut.WHOLE;
    private int part, asked, most = 900;
    private String said;

    EditPage(Look.Air air, Runnable closed) {
        super(air, "Edit picture", closed);
        save.usual = true;
        for (Darkroom.Tone t : Darkroom.Tone.values()) looks.add(new Thumb(t.label, () -> tone == t, () -> tone = t));
        for (Darkroom.Frame f : Darkroom.Frame.values()) frames.add(new Thumb(f.label, () -> frame == f, () -> frame = f));
        for (Darkroom.Cut c : Darkroom.Cut.values()) cuts.add(new Thumb(c.label, () -> cut == c, () -> cut = c));
        for (JComponent c : List.of(tabs, words, copy, save)) add(c);
        for (List<Thumb> l : List.of(looks, frames, cuts)) for (Thumb t : l) add(t);
    }

    void open(Window over, Path picture, long taken) {
        file = picture;
        day = Instant.ofEpochMilli(taken).atZone(ZoneId.systemDefault()).toLocalDate();
        raw = shown = null;
        tone = Darkroom.Tone.PLAIN;
        frame = Darkroom.Frame.NONE;
        cut = Darkroom.Cut.WHOLE;
        for (List<Thumb> l : List.of(looks, frames, cuts)) for (Thumb t : l) t.small = null;
        said = null;
        words.setText("");
        tab(0);
        int id = ++asked;
        new Thread(() -> {
            try {
                BufferedImage i = ImageIO.read(picture.toFile()), flat = new BufferedImage(i.getWidth(), i.getHeight(), BufferedImage.TYPE_INT_RGB);
                Graphics2D g = flat.createGraphics();
                g.drawImage(i, 0, 0, null);
                g.dispose();
                SwingUtilities.invokeLater(() -> {
                    if (!picture.equals(file) || id > asked) return;
                    raw = flat;
                    again();
                    thumbs();
                });
            } catch (IOException | RuntimeException e) {
                SwingUtilities.invokeLater(() -> say("This picture can't be read."));
            }
        }, "picture").start();
        show(over);
    }

    @Override
    JComponent first() { return this; }

    @Override
    int most() { return 1000; }

    private void tab(int i) {
        part = i;
        tabs.set(i);
        arrange(page);
        repaint();
    }

    /** The New Year has a frame of its own, for pictures from around it. */
    private boolean there(Darkroom.Frame f) { return f != Darkroom.Frame.YEAR || day.getMonthValue() == 12 && day.getDayOfMonth() > 25 || day.getDayOfYear() < 7; }

    @Override
    void arrange(Rectangle r) {
        int y = r.y + r.height - LOW, x = r.x + PAD, w = r.width - 2 * PAD;
        tabs.setBounds(x, y, tabs.need() + 10, 34);
        words.setBounds(r.x + r.width - PAD - 280, y - 2, 280, 38);
        words.setVisible(frame.words());
        for (int p = 0; p < 3; p++) {
            List<Thumb> all = List.of(looks, frames, cuts).get(p), here = new ArrayList<>();
            for (int i = 0; i < all.size(); i++) {
                boolean yes = p == part && (p != 1 || there(Darkroom.Frame.values()[i]));
                all.get(i).setVisible(yes);
                if (yes) here.add(all.get(i));
            }
            int gap = 7, tw = Math.min(104, (w + gap) / Math.max(1, here.size()) - gap), at = x + (w - here.size() * (tw + gap) + gap) / 2;
            for (Thumb t : here) {
                t.setBounds(at, y + 44, tw, ROW - 8);
                at += tw + gap;
            }
        }
        Dimension c = copy.getPreferredSize(), s = save.getPreferredSize();
        int bx = r.x + (r.width - c.width - s.width - 12) / 2, by = r.y + r.height - 58;
        copy.setBounds(bx, by, c.width, c.height);
        save.setBounds(bx + c.width + 12, by, s.width, s.height);
        for (Look.Btn b : List.of(copy, save)) b.setEnabled(raw != null);
    }

    private void say(String s) {
        said = s;
        repaint();
    }

    private Darkroom.Order order() {
        return new Darkroom.Order(tone, cut, 0.5f, frame, words.said(), day.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)), String.valueOf(day.plusDays(10).getYear()));
    }

    /** Makes the picture anew, as large as it is shown. */
    private void again() {
        said = null;
        if (raw == null) return;
        int id = ++asked;
        Darkroom.Order o = order();
        BufferedImage from = raw;
        new Thread(() -> {
            BufferedImage i = Darkroom.make(from, o, most);
            SwingUtilities.invokeLater(() -> {
                if (id != asked) return;
                shown = i;
                repaint();
            });
        }, "darkroom").start();
        arrange(page);
        repaint();
    }

    /** Every look and every frame on this picture. */
    private void thumbs() {
        BufferedImage from = raw;
        String year = order().year();
        new Thread(() -> {
            int w = 264, h = 168;
            double k = Math.min(from.getWidth() / (double) w, from.getHeight() / (double) h);
            int cw = (int) (w * k), ch = (int) (h * k), cx = (from.getWidth() - cw) / 2, cy = (from.getHeight() - ch) / 2;
            List<BufferedImage> all = new ArrayList<>();
            for (Darkroom.Tone t : Darkroom.Tone.values()) all.add(Darkroom.tone(Darkroom.scaled(from, cx, cy, cw, ch, w / 2, h / 2), t));
            for (Darkroom.Frame f : Darkroom.Frame.values()) all.add(Darkroom.frame(Darkroom.scaled(from, cx, cy, cw, ch, w, h), new Darkroom.Order(Darkroom.Tone.PLAIN, Darkroom.Cut.WHOLE, 0, f, "Hello", "", year)));
            for (Darkroom.Cut c : Darkroom.Cut.values()) all.add(Darkroom.cut(from, c, 0.5f, h));
            SwingUtilities.invokeLater(() -> {
                if (from != raw) return;
                int i = 0;
                for (List<Thumb> l : List.of(looks, frames, cuts)) for (Thumb t : l) t.small = all.get(i++);
                repaint();
            });
        }, "thumbs").start();
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        int w = r.width - 2 * PAD, h = r.height - TOP - LOW - 12;
        if (raw == null || shown == null) {
            if (said == null) p.text("One moment…", Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + TOP + h / 2.0, Look.white(195), 0.5);
        } else {
            double k = Math.min(w / (double) shown.getWidth(), h / (double) shown.getHeight()), pw = shown.getWidth() * k, ph = shown.getHeight() * k, x = r.x + (r.width - pw) / 2, y = r.y + TOP + (h - ph) / 2;
            p.round(x - 3, y - 1, pw + 6, ph + 7, 5, new Color(2, 4, 12, 90));
            p.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            p.g.drawImage(shown, p.atX(x), p.atY(y), p.px(pw), p.px(ph), null);
        }
        int need = Math.clamp(Math.max(p.px(w), p.px(h)), 300, 2000);
        if (need != most) {
            most = need;
            SwingUtilities.invokeLater(() -> { if (raw != null) again(); });
        }
        if (said != null) p.text(p.trim(said, Look.BODY, 13f, (r.width - copy.getWidth() - save.getWidth()) / 2.0 - PAD - 20), Look.BODY, 13f, r.x + PAD, r.y + r.height - 34, Look.white(210), 0);
    }

    /** Does something with the picture in its real size, and says what came of it. */
    private void large(String busy, java.util.function.Function<BufferedImage, String> then) {
        if (raw == null) return;
        BufferedImage from = raw;
        Darkroom.Order o = order();
        say(busy);
        new Thread(() -> {
            String s = then.apply(Darkroom.make(from, o, 0));
            SwingUtilities.invokeLater(() -> say(s));
        }, "darkroom").start();
    }

    private void copy() { large("One moment…", i -> PhotoPage.copy(i) ? "Copied. Paste it into a chat." : "Another program is using the clipboard."); }

    private void save() {
        Path old = file;
        large("One moment…", i -> {
            String name = old.getFileName().toString().replaceFirst("(?i)\\.png$", "").replaceFirst(" edited( \\d+)?$", "");
            Path to = old.resolveSibling(name + " edited.png");
            for (int n = 2; Files.exists(to); n++) to = old.resolveSibling(name + " edited " + n + ".png");
            try {
                ImageIO.write(i, "png", to.toFile());
                return "Saved next to the old one.";
            } catch (IOException e) {
                return "It couldn't be saved.";
            }
        });
    }

    /** One look, frame or shape, on the picture itself. */
    private final class Thumb extends JToggleButton {
        private final BooleanSupplier on;
        private BufferedImage small, fit;
        private int fitted;

        Thumb(String name, BooleanSupplier on, Runnable act) {
            super(name);
            this.on = on;
            Look.plain(this);
            addActionListener(e -> {
                act.run();
                again();
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Look.Pen p = new Look.Pen(g0);
            int w = getWidth(), h = getHeight();
            p.tile(w, h, getModel().isRollover(), on.getAsBoolean(), Look.keys(this));
            if (small != null) {
                double mw = w - 14, mh = h - 34, k = Math.min(mw / small.getWidth(), mh / small.getHeight()), iw = small.getWidth() * k, ih = small.getHeight() * k;
                int pw = Math.max(1, p.px(iw));
                if (fit == null || fitted != pw * 31 + System.identityHashCode(small)) {
                    fit = Darkroom.scaled(small, 0, 0, small.getWidth(), small.getHeight(), pw, Math.max(1, p.px(ih)));
                    fitted = pw * 31 + System.identityHashCode(small);
                }
                p.g.drawImage(fit, p.atX((w - iw) / 2), p.atY(7 + (mh - ih) / 2), null);
            }
            p.text(p.trim(getText(), Look.MEDIUM, 12f, w - 8), Look.MEDIUM, 12f, w / 2.0, h - 9, Look.white(on.getAsBoolean() ? 255 : 190), 0.5);
            p.done();
        }
    }
}
