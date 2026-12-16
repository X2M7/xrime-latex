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
        byte[] data = RenderRequest.compressedArticle(text, reduced);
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
        assertTrue(wrapped.endsWith(body + "\n\\end{minipage}}"));
        assertFalse(wrapped.contains("\\textcolor"));
        assertFalse(wrapped.contains("\\strut"));
        assertFalse(wrapped.contains("\\hfill"));
        assertTrue(source("$x$ 与 $y$", false).contains("$x$ 与 $y$"));
    }

    @Test public void rejectsMalformedInputAndEnforcesIndependentLimits() throws Exception {
        for (String body : new String[]{null, "\t\r\n", "\ud800", "x\udfff", "x\0", "\u001bx", "x\u007f"}) {
            assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressedArticle(body, false));
            assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressed(body));
        }
        String full = "一".repeat(4096);
        assertTrue(source(full, false).contains(full));
        assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressedArticle(full + "x", true));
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
        IOException error = assertThrows(IOException.class, () -> RenderRequest.compressedArticle(body.toString(), false));
        assertEquals("Request too large", error.getMessage());
    }
}
