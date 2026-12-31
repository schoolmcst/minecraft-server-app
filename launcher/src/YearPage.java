// Your year in Minecraft as a picture, to look at and to show to friends.

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import javax.imageio.ImageIO;
import javax.swing.*;

final class YearPage extends Page {
    private static final int TOP = 74, LOW = 68;

    private final Look.Btn copy = new Look.Btn("Copy picture", Look.Icon.COPY, false, this::copy), save = new Look.Btn("Save picture", Look.Icon.SAVE, false, this::save);
    private int newest, year;
    private final Tabs years = new Tabs(List.of("0000", "0000"), i -> show(newest - i));
    private Year now;
    private double far;
    private BufferedImage poster;
    private String said;

    YearPage(Look.Air air, Runnable closed) {
        super(air, "", closed);
        copy.usual = true;
        for (JComponent c : List.of(copy, save, years)) add(c);
    }

    /** The year that is worth looking back at: this one, or in January the last one. */
    static int current() {
        LocalDate d = LocalDate.now();
        return d.getMonthValue() == 1 ? d.getYear() - 1 : d.getYear();
    }

    void open(Window over) {
        newest = current();
        for (int i = 0; i < 2; i++) years.name(i, String.valueOf(newest - i));
        years.setVisible(Year.any(newest - 1));
        show(newest);
        show(over);
    }

    @Override
    JComponent first() { return copy; }

    @Override
    int most() { return 900; }

    private void show(int y) {
        year = y;
        title = "Your " + y;
        years.set(newest - y);
        now = null;
        poster = null;
        said = null;
        far = 0;
        for (JComponent c : List.of(copy, save)) c.setVisible(false);
        repaint();
        new Thread(() -> {
            Year got = Year.look(y, d -> {
                far = d;
                repaint();
            });
            SwingUtilities.invokeLater(() -> {
                if (y != year) return;
                now = got;
                if (got.seconds >= 60) Poster.ahead(got);
                for (JComponent c : List.of(copy, save)) c.setVisible(got.seconds >= 60);
                repaint();
            });
        }, "year").start();
    }

    @Override
    void arrange(Rectangle r) {
        years.setBounds(close.getX() - 14 - years.need() - 10, r.y + 21, years.need() + 10, 34);
        Dimension c = copy.getPreferredSize(), s = save.getPreferredSize();
        int x = r.x + (r.width - c.width - s.width - 12) / 2, y = r.y + r.height - LOW + 13;
        copy.setBounds(x, y, c.width, c.height);
        save.setBounds(x + c.width + 12, y, s.width, s.height);
    }

    @Override
    void draw(Look.Pen p, Rectangle r) {
        if (now != null && now.seconds < 60) {
            p.lines("Minecraft hasn't written down anything about " + year + " on this computer.", Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + 220, 460, 22, 5, Look.white(195), 0.5);
            return;
        }
        if (now == null) {
            p.pie(r.x + r.width / 2.0, r.y + 210, 18, far);
            p.text("Reading your year…", Look.BODY, 14.5f, r.x + r.width / 2.0, r.y + 260, Look.white(195), 0.5);
            return;
        }
        double w = Math.min(r.width - 2 * PAD, (r.height - TOP - LOW) * Poster.W / (double) Poster.H), h = w * Poster.H / Poster.W, x = r.x + (r.width - w) / 2;
        int x0 = p.atX(x), y0 = p.atY(r.y + TOP), wide = p.atX(x + w) - x0;
        if (poster == null || poster.getWidth() != wide) poster = Poster.draw(now, wide, () -> {
            poster = null;
            repaint();
        });
        p.g.setPaint(new TexturePaint(poster, new Rectangle(x0, y0, poster.getWidth(), poster.getHeight())));
        p.g.fillRoundRect(x0, y0, poster.getWidth(), poster.getHeight(), p.px(28), p.px(28));
        p.ring(x, r.y + TOP, w, h, 14, 1, Look.white(60));
        if (said != null) p.text(said, Look.BODY, 13f, r.x + PAD, r.y + r.height - LOW + 37, Look.white(210), 0);
    }

    private BufferedImage large() { return Poster.draw(now, Poster.LARGE, () -> { }); }

    private void copy() {
        said = PhotoPage.copy(large()) ? "Copied. Paste it into a chat." : "Another program is using the clipboard. Try again.";
        repaint();
    }

    private void save() {
        Path f = Kit.MINECRAFT.resolve("screenshots").resolve("My " + year + " in Minecraft.png");
        try {
            Files.createDirectories(f.getParent());
            ImageIO.write(large(), "png", f.toFile());
            said = "Saved. It's under Pictures, too.";
        } catch (IOException e) {
            said = "It couldn't be saved.";
        }
        repaint();
    }
}
