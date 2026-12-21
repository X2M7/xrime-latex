package com.x2m7.xrime.latex;

import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.Base64;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class DesktopTest {
    private static void checkLayout() throws IOException {
        for (String value : new String[]{"", "NaN", "Infinity", "0", "-1", "7", "invalid"}) {
            var input = new StringReader("[Xwayland]\nScale=" + value + "\n[Other]\nScale=2");
            if (AdaptiveWindow.readScale(new BufferedReader(input)) != 0) throw new AssertionError(value);
        }
        var kde = new StringReader("[Other]\nScale=1\n[Xwayland]\nScale=2.1\n");
        if (AdaptiveWindow.readScale(new BufferedReader(kde)) != 2.1) throw new AssertionError();

        Rectangle small = new Rectangle(-640, 0, 640, 440);
        Rectangle large = new Rectangle(0, 30, 2443, 1326);
        Dimension compact = AdaptiveWindow.preferred(small, 1);
        Dimension expanded = AdaptiveWindow.preferred(large, 2.1 / 2);
        if (compact.width >= small.width || compact.height >= small.height ||
                expanded.width <= compact.width || expanded.height <= compact.height ||
                expanded.width > large.width || expanded.height > large.height) throw new AssertionError();
        if (!AdaptiveWindow.preferred(new Rectangle(1920, 1080), 1).equals(
                AdaptiveWindow.preferred(new Rectangle(-1920, 100, 1920, 1080), 1))) throw new AssertionError();

        var image = new BufferedImage(1000, 500, BufferedImage.TYPE_INT_RGB);
        if (!Desktop.previewSize(image, 400).equals(new Dimension(400, 200)) ||
                !Desktop.previewSize(image, 2000).equals(new Dimension(1000, 500)) ||
                !Desktop.previewSize(image, 0).equals(new Dimension(1, 1))) throw new AssertionError();
    }

    private static void checkLauncher() throws IOException {
        Path dir = Files.createTempDirectory("Rime 测试");
        Path ready = dir.resolve(".xrime-latex-ready");
        Path open = dir.resolve(".xrime-latex-open");
        try {
            // Standalone, pre-armed by systemd, and a request arriving during startup.
            for (int i = 0; i < 3; ++i) {
                if (i > 0) Files.createFile(ready);
                if (i == 2) Files.move(ready, open);
                try (Launcher launcher = new Launcher(dir)) {
                    if (launcher.poll() || Files.exists(open)) throw new AssertionError();
                    for (int j = 0; j < 2; ++j) {
                        Files.move(ready, open);
                        if (!launcher.poll() || launcher.poll() || !Files.exists(ready)) throw new AssertionError();
                    }
                }
                if (Files.exists(ready) || Files.exists(open)) throw new AssertionError();
            }
        } finally {
            Files.deleteIfExists(ready);
            Files.deleteIfExists(open);
            Files.deleteIfExists(dir.resolve(".xrime-latex-lock"));
            Files.delete(dir);
        }
    }

    public static void main(String[] args) throws Exception {
        checkLayout();
        checkLauncher();
        String text = "中文 $x$\n\\[y^2\\]";
        String url = Desktop.address(text, false);
        if (!url.matches("https://tex\\.xumin\\.net/jpgb/[a-zA-Z0-9_-]+")) throw new AssertionError();
        byte[] compressed = Base64.getUrlDecoder().decode(url.substring(url.lastIndexOf('/') + 1));
        try (var in = new InflaterInputStream(new ByteArrayInputStream(compressed), new Inflater(true))) {
            if (!new String(in.readAllBytes(), UTF_8).contains(text)) throw new AssertionError();
        }
        for (String invalid : new String[]{" ", "a".repeat(4097), "\0"}) {
            try {
                Desktop.address(invalid, false);
                throw new AssertionError();
            } catch (IllegalArgumentException expected) {}
        }
        System.out.println("Desktop tests passed");
    }
}
