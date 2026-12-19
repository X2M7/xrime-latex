package com.x2m7.xrime.latex;

import java.io.*;
import java.nio.file.*;
import java.util.Base64;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public class DesktopTest {
    public static void main(String[] args) throws Exception {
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
        Path dir = Files.createTempDirectory("Rime 测试");
        Path ready = dir.resolve(".xrime-latex-ready");
        try (Launcher launcher = new Launcher(dir)) {
            if (launcher.poll()) throw new AssertionError();
            Files.move(ready, dir.resolve(".xrime-latex-open"));
            if (!launcher.poll() || launcher.poll() || !Files.exists(ready)) throw new AssertionError();
        }
        Files.delete(dir.resolve(".xrime-latex-lock"));
        Files.delete(dir);
        System.out.println("Desktop tests passed");
    }
}
