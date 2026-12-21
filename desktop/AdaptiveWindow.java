package com.x2m7.xrime.latex;

import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.*;

/** Account for KDE's common XWayland coordinate scale, not the raw DPI of each panel. */
final class AdaptiveWindow {
    private static double scale;
    private static long stamp = -1;
    private static Path config;
    private final JFrame frame;
    private final JTextArea source;
    private final JSplitPane split;
    private final JPanel bottom;
    private final Timer settle;
    private Rectangle previous;
    private double previousUnit;

    // Called before any initialization of the AWT toolkit.
    static void init() {
        if (System.getProperty("sun.java2d.uiScale") != null ||
                System.getenv("WAYLAND_DISPLAY") == null ||
                !System.getenv().getOrDefault("XDG_CURRENT_DESKTOP", "").contains("KDE")) return;
        String home = System.getenv("XDG_CONFIG_HOME");
        config = (home == null || home.isBlank() ? Path.of(System.getProperty("user.home"), ".config")
                : Path.of(home)).resolve("kwinrc");
        updateScale();
        if (scale > 0) {
            System.setProperty("sun.java2d.uiScale", Long.toString(Math.max(1, Math.round(scale))));
        }
    }

    static double readScale(BufferedReader reader) throws IOException {
        boolean section = false;
        for (String line; (line = reader.readLine()) != null;) {
            line = line.trim();
            if (line.startsWith("[")) section = line.equals("[Xwayland]");
            if (section && line.startsWith("Scale=")) {
                try {
                    double value = Double.parseDouble(line.substring(6).trim());
                    if (value >= 0.75 && value <= 6) return value;
                } catch (NumberFormatException ignored) {
                    // Fall back to the toolkit scale for malformed entries.
                }
                break;
            }
        }
        return 0;
    }

    private static void updateScale() {
        if (config == null) return;
        try {
            long modified = Files.getLastModifiedTime(config).toMillis();
            if (stamp == modified) return;
            try (BufferedReader reader = Files.newBufferedReader(config)) {
                double value = readScale(reader);
                // KWin may remove the key when resetting to 100% during this session.
                scale = value == 0 && scale > 0 ? 1 : value;
                stamp = modified;
            }
        } catch (IOException ignored) {
            // Keep the last usable value during a settings update.
        }
    }

    AdaptiveWindow(JFrame frame, JTextArea source, JSplitPane split, JPanel bottom) {
        this.frame = frame;
        this.source = source;
        this.split = split;
        this.bottom = bottom;
        settle = new Timer(280, e -> fit(false));
        settle.setRepeats(false);
        frame.addComponentListener(new ComponentAdapter() {
            public void componentMoved(ComponentEvent e) { settle.restart(); }
            public void componentResized(ComponentEvent e) { settle.restart(); }
        });
        frame.addPropertyChangeListener("graphicsConfiguration", e -> settle.restart());
        // Also cover resolution or panel changes that do not move the window.
        Timer monitor = new Timer(1800, e -> {
            if (frame.isShowing() && !settle.isRunning()) fit(false);
        });
        monitor.start();
    }

    private GraphicsConfiguration screen(boolean opening) {
        if (opening) {
            PointerInfo pointer = MouseInfo.getPointerInfo();
            if (pointer != null) {
                GraphicsConfiguration gc = pointer.getDevice().getDefaultConfiguration();
                if (gc.getBounds().contains(pointer.getLocation())) return gc;
            }
        }
        Rectangle bounds = frame.getBounds();
        GraphicsConfiguration best = frame.getGraphicsConfiguration();
        long most = 0;
        for (GraphicsDevice device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            GraphicsConfiguration gc = device.getDefaultConfiguration();
            Rectangle overlap = gc.getBounds().intersection(bounds);
            if (!overlap.isEmpty() && (long)overlap.width * overlap.height > most) {
                best = gc;
                most = (long)overlap.width * overlap.height;
            }
        }
        return most > 0 ? best : GraphicsEnvironment.getLocalGraphicsEnvironment()
                .getDefaultScreenDevice().getDefaultConfiguration();
    }

    private static int px(double value) { return Math.max(1, (int)Math.round(value)); }

    static Dimension preferred(Rectangle area, double unit) {
        double height = Math.min(980 * unit, Math.max(550 * unit, area.height * .73));
        double width = Math.min(1220 * unit, Math.max(740 * unit, area.width * .53));
        int h = px(Math.min(area.height * .90, height));
        int w = px(Math.min(area.width * .94, Math.min(1.8 * h, width)));
        return new Dimension(w, h);
    }

    private static void textSizes(Container panel, double unit) {
        for (Component child : panel.getComponents()) {
            child.setFont(new Font(Font.DIALOG, Font.PLAIN, px((child instanceof JButton ? 15 : 14) * unit)));
            if (child instanceof JPanel p) textSizes(p, unit);
        }
    }

    void fit(boolean opening) {
        if ((frame.getExtendedState() & JFrame.MAXIMIZED_BOTH) != 0 ||
                (!opening && (frame.getExtendedState() & JFrame.ICONIFIED) != 0)) return;
        updateScale();
        GraphicsConfiguration gc = screen(opening);
        Rectangle area = new Rectangle(gc.getBounds());
        Insets insets = Toolkit.getDefaultToolkit().getScreenInsets(gc);
        area.x += insets.left;
        area.y += insets.top;
        area.width -= insets.left + insets.right;
        area.height -= insets.top + insets.bottom;
        if (area.width <= 0 || area.height <= 0) return;
        double unit = scale == 0 ? 1 : scale / gc.getDefaultTransform().getScaleX();
        // Do not override a manual resize or move on the same screen.
        if (area.equals(previous) && Math.abs(previousUnit - unit) < .005) return;
        previous = area;
        previousUnit = unit;
        // On tiny displays keep all controls and the notice reachable.
        unit = Math.min(unit, Math.min(area.width / 470.0, area.height / 390.0));
        int pad = px(12 * unit);
        source.setFont(new Font(Font.DIALOG, Font.PLAIN, px(18 * unit)));
        source.setMargin(new Insets(pad, pad, pad, pad));
        textSizes(bottom, unit);
        bottom.setBorder(BorderFactory.createEmptyBorder(pad / 2, pad, pad, pad));
        split.setDividerSize(px(9 * unit));
        Dimension size = preferred(area, unit);
        int controls = bottom.getComponent(0).getPreferredSize().width + 2 * pad;
        frame.setMinimumSize(new Dimension(Math.min(size.width, Math.max(controls, px(430 * unit))),
                Math.min(size.height, px(340 * unit))));
        int x = area.x + (area.width - size.width) / 2;
        int y = area.y + (area.height - size.height) / 2;
        if (!opening && frame.isShowing()) {
            x = Math.max(area.x, Math.min(frame.getX(), area.x + area.width - size.width));
            y = Math.max(area.y, Math.min(frame.getY(), area.y + area.height - size.height));
        }
        frame.setBounds(x, y, size.width, size.height);
        frame.validate();
    }
}
