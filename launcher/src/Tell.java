// For the automatic tests: writes down what can be pressed in the window, and where. Only with -Doxygen.tell=<file>.

import java.awt.*;
import java.io.IOException;
import java.nio.file.*;
import javax.swing.*;

final class Tell {
    private Tell() { }

    private static String before = "";

    static void watch(JFrame w) {
        String to = System.getProperty("oxygen.tell");
        if (to == null) return;
        new Timer(250, e -> {
            StringBuilder b = new StringBuilder();
            Container c = w.getContentPane();
            b.append(c.getWidth()).append('\t').append(c.getHeight()).append('\n');
            Component page = w.getGlassPane();
            look(page.isVisible() ? (Container) page : c, c, b);
            if (b.toString().equals(before)) return;
            before = b.toString();
            try {
                Path tmp = Path.of(to + ".tmp");
                Files.writeString(tmp, before);
                Files.move(tmp, Path.of(to), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) { before = ""; }
        }).start();
    }

    private static void look(Container in, Container all, StringBuilder b) {
        for (Component c : in.getComponents()) {
            if (!c.isVisible()) continue;
            if (c instanceof AbstractButton x && c.isEnabled()) {
                String n = x.getText().isEmpty() ? x.getAccessibleContext().getAccessibleName() : x.getText();
                write(b, n + (x.isSelected() ? " *" : ""), SwingUtilities.convertRectangle(in, c.getBounds(), all));
            } else if (c instanceof Page.Grid<?> l) grid(l, all, b);
            else if (c instanceof JTextField t) write(b, "field " + t.getAccessibleContext().getAccessibleName(), SwingUtilities.convertRectangle(in, c.getBounds(), all));
            if (c instanceof Container x) look(x, all, b);
        }
    }

    private static <T> void grid(Page.Grid<T> l, Container all, StringBuilder b) {
        for (int i = Math.max(0, l.getFirstVisibleIndex()); i <= l.getLastVisibleIndex() && i < l.model.size(); i++) {
            Rectangle r = l.getCellBounds(i, i);
            if (r != null && l.getVisibleRect().contains(new Point(r.x + r.width / 2, r.y + r.height / 2))) write(b, "tile " + l.name(l.model.get(i)), SwingUtilities.convertRectangle(l, r, all));
        }
    }

    private static void write(StringBuilder b, String n, Rectangle r) { b.append(n).append('\t').append(r.x + r.width / 2).append('\t').append(r.y + r.height / 2).append('\t').append(r.width).append('\t').append(r.height).append('\n'); }
}
