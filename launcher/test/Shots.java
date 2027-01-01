import java.awt.*;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.List;
import java.util.stream.Stream;
import javax.swing.*;

// Tests only: opens the launcher with the real Modrinth, looks at the best mods, gets a whole set with one click and takes pictures on the way.
//      java -cp build/classes:<this> Shots <folder for the pictures>     (tools/ask.py shots)
public class Shots {
    private static Window w;
    private static String to;

    private static Object of(Object o, String name) throws Exception {
        for (Class<?> c = o.getClass(); c != null; c = c.getSuperclass()) try {
            Field f = c.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(o);
        } catch (NoSuchFieldException ignored) { }
        throw new NoSuchFieldException(name);
    }

    private static void shot(String name) throws Exception {
        JRootPane r = w.getRootPane();
        BufferedImage i = new BufferedImage(r.getWidth(), r.getHeight(), BufferedImage.TYPE_INT_RGB);
        SwingUtilities.invokeAndWait(() -> r.paint(i.createGraphics()));
        javax.imageio.ImageIO.write(i, "png", Path.of(to, "launcher-" + name + ".png").toFile());
    }

    private static AbstractButton find(Container c, String text) {
        for (Component x : c.getComponents()) {
            if (x instanceof AbstractButton b && b.isVisible() && (text.equals(b.getText()) || text.equals(b.getAccessibleContext().getAccessibleName()))) return b;
            if (x instanceof Container y && x.isVisible() && find(y, text) instanceof AbstractButton b) return b;
        }
        return null;
    }

    private static void press(String text) throws Exception {
        Container c = w.getGlassPane().isVisible() ? (Container) w.getGlassPane() : w.getContentPane();
        SwingUtilities.invokeAndWait(() -> {
            if (find(c, text) instanceof AbstractButton b) b.doClick(0);
            else System.out.println("no button " + text);
        });
    }

    private static void click(Component c, int x, int y) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (int id : new int[]{MouseEvent.MOUSE_MOVED, MouseEvent.MOUSE_PRESSED, MouseEvent.MOUSE_RELEASED})
                c.dispatchEvent(new MouseEvent(c, id, System.currentTimeMillis(), id == MouseEvent.MOUSE_MOVED ? 0 : InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, id == MouseEvent.MOUSE_MOVED ? 0 : MouseEvent.BUTTON1));
        });
    }

    private static List<String> files(Path p) throws Exception {
        if (!Files.isDirectory(p)) return List.of();
        try (Stream<Path> s = Files.list(p)) {
            return s.map(f -> f.getFileName().toString()).sorted().toList();
        }
    }

    public static void main(String[] a) throws Exception {
        to = a[0];
        Kit.loadSettings();
        Kit.set("news", "x");
        SwingUtilities.invokeAndWait(() -> {
            w = new Window();
            w.setSize(1180, 720);
            w.setLocation(0, 0);
            w.setVisible(true);
            w.load();
        });
        Thread.sleep(12000);
        shot("main");
        press("Mods");
        Thread.sleep(3000);
        press("Best");
        Thread.sleep(12000);
        shot("best");
        Object page = of(w, "modPage");
        JList<?> grid = (JList<?>) of(page, "tops");
        for (int y = 560; y < grid.getHeight(); y += 400) {
            int at = y;
            SwingUtilities.invokeAndWait(() -> grid.scrollRectToVisible(new Rectangle(0, at, 10, 430)));
            Thread.sleep(6000);
            shot("best-" + y);
        }
        SwingUtilities.invokeAndWait(() -> grid.scrollRectToVisible(new Rectangle(0, 0, 10, 10)));
        Path mods = ((Setup) of(page, "setup")).mods();
        for (int set = 0; set < 3; set++) {
            Rectangle r = grid.getCellBounds(set, set);
            click(grid, r.x + r.width - 40, r.y + r.height - 40);
            Thread.sleep(400);
            if (set == 0) shot("best-getting");
            for (int i = 0; i < 120 && !((java.util.Map<?, ?>) of(page, "coming")).isEmpty(); i++) Thread.sleep(1000);
            System.out.println("after set " + set + ": " + of(page, "trouble") + " " + files(mods));
            String needed = List.of("cloth-config", "CreativeCore", "prickle").get(set); // another mod that one of this set can't do without
            if (files(mods).stream().noneMatch(f -> f.toLowerCase().startsWith(needed.toLowerCase()))) System.out.println("MISSING: " + needed);
        }
        Thread.sleep(2000);
        shot("best-all");
        press("Yours");
        Thread.sleep(4000);
        shot("yours");
        System.exit(0);
    }
}
