package com.x2m7.xrime.latex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import org.junit.Test;

public class ArticleTest {
    private static String source(String text, boolean reduced) throws Exception {
        return source(text, RenderFormat.PNG, reduced);
    }

    private static String source(String text, RenderFormat format, boolean reduced) throws Exception {
        byte[] data = RenderRequest.compressedArticle(text, format, reduced);
        Inflater inflater = new Inflater(true);
        try (InflaterInputStream stream =
                     new InflaterInputStream(new ByteArrayInputStream(data), inflater)) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            inflater.end();
        }
    }

    @Test public void preservesInlineMathParagraphsAndTrailingComments() throws Exception {
        String body = "$x$ 的定义\n\n\\textbf{中文标题}\n\\[x^2=2\\]\n后文 $y$% 尾注";
        String wrapped = source(body.replace("\n", "\r\n"), false);
        assertTrue(wrapped.startsWith("\\scalebox{1.6}{\\begin{minipage}{18cm}\n"));
        assertTrue(wrapped.contains(body + "\n\\par}"));
        assertTrue(wrapped.endsWith("\\end{minipage}}"));
        assertFalse(wrapped.contains("\\textcolor"));
        assertFalse(wrapped.contains("\\strut"));
        assertFalse(wrapped.contains("\\hfill"));
        assertTrue(source("$x$ 与 $y$", false).contains("$x$ 与 $y$"));
    }

    @Test public void fitsShortTextAndDisplaysWithoutReplayingUserCommands() throws Exception {
        for (String equation : new String[]{"\\[E=mc^2\\]", "$$E=mc^2$$",
                "\\begin{equation*}E=mc^2\\end{equation*}",
                "\\begin{align*}x&=1\\\\y&=2\\end{align*}",
                "\\begin{gather*}x=1\\\\y=2\\end{gather*}",
                "\\[\\begin{aligned}x&=1\\\\y&=2\\end{aligned}\\]"}) {
            String body = "设\n" + equation + "% 尾注";
            String wrapped = source(body, RenderFormat.JPEG, false);
            assertTrue(wrapped.contains(body + "\n\\par}"));
            assertEquals(wrapped.indexOf(body), wrapped.lastIndexOf(body));
            assertTrue(wrapped.contains("\\unvcopy2"));
            assertTrue(wrapped.contains("\\hss\\box0\\hss"));
            assertTrue(wrapped.contains("\\else\\box2\\fi"));
        }
        for (String body : new String[]{"正文 $x$ 与 $y$", "\\[x\\tag{1}\\]",
                "\\[a\\]\\begin{equation}b\\end{equation}"}) {
            assertFalse(source(body, RenderFormat.JPEG, false).contains("\\xrScan"));
        }
    }

    @Test public void jpegUsesLargerScaleAndCanReduceForLongPages() throws Exception {
        String body = "你好 $x^2$";
        assertTrue(source(body, RenderFormat.JPEG, false).startsWith("\\scalebox{4}"));
        assertTrue(source(body, RenderFormat.PNG, false).startsWith("\\scalebox{1.6}"));
        String longBody = "有 $v=1$。\n\n".repeat(200).trim();
        String normal = source(longBody, RenderFormat.JPEG, false);
        String reduced = source(longBody, RenderFormat.JPEG, true);
        assertTrue(normal.startsWith("\\scalebox{1.6}"));
        assertTrue(reduced.startsWith("\\scalebox{0.9}"));
        assertTrue(reduced.contains(longBody));
    }

    @Test public void rejectsMalformedInputAndEnforcesIndependentLimits() throws Exception {
        for (String body : new String[]{null, "\t\r\n", "\ud800", "x\udfff", "x\0", "\u001bx", "x\u007f"}) {
            assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressedArticle(body, RenderFormat.PNG, false));
            assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressed(body));
        }
        String full = "一".repeat(4096);
        assertTrue(source(full, false).contains(full));
        assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressedArticle(full + "x", RenderFormat.PNG, true));
        assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressed(full));
    }

    @Test public void usesSmallerSizesForLongPagesWithoutDroppingContent() throws Exception {
        String dense = "一二三四五六七八九十".repeat(300);
        String manyParagraphs = "一\n\n二\n\n".repeat(40).trim();
        assertTrue(source(dense, false).startsWith("\\scalebox{1.25}"));
        assertTrue(source(manyParagraphs, false).startsWith("\\scalebox{1}"));
        String reduced = source(dense, true);
        assertTrue(reduced.startsWith("\\scalebox{0.9}"));
        assertTrue(reduced.contains(dense));
    }

    @Test public void refusesOversizedCompressedPathRatherThanClippingIt() {
        Random random = new Random(1234);
        StringBuilder body = new StringBuilder();
        for (int i = 0; i < 4096; i++) {
            body.append((char) (0x4e00 + random.nextInt(0x4fff)));
        }
        IOException error = assertThrows(IOException.class, () -> RenderRequest.compressedArticle(body.toString(), RenderFormat.PNG, false));
        assertEquals("Request too large", error.getMessage());
    }
}
