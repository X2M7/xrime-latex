package com.x2m7.xrime.latex;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.Inflater;
import java.util.zip.InflaterInputStream;

import org.junit.Test;

public class RenderRequestTest {
    @Test public void acceptsRawAndDelimitedExpressions() {
        String formula = "\\frac{a}{b}";
        for (String text : new String[]{formula, " $" + formula + "$ ", "$$" + formula + "$$",
                "\\(" + formula + "\\)", "\\[" + formula + "\\]"}) {
            assertEquals(formula, RenderRequest.expression(text));
        }
    }

    @Test public void rejectsInvalidOrEmptyInputBeforeConnection() {
        for (String text : new String[]{null, " \t\n", "$", "$$", "$$$", "$$ $$", "\\( \\)",
                "\\[\\]", "x\0y", "\ud800", "x".repeat(513)}) {
            assertThrows(IllegalArgumentException.class, () -> RenderRequest.compressed(text));
        }
        assertEquals(512, RenderRequest.expression("x".repeat(512)).length());
    }

    @Test public void rawDeflateUsesUtf8AndPreservesLatex() throws Exception {
        String expression = "\\text{测试} + x^2 / y \\times 50\\%";
        byte[] compressed = RenderRequest.compressed(expression);
        Inflater inflater = new Inflater(true);
        try (InflaterInputStream stream =
                     new InflaterInputStream(new ByteArrayInputStream(compressed), inflater)) {
            assertEquals("\\scalebox{3}{$\\displaystyle " + expression + "\n$}",
                    new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } finally {
            inflater.end();
        }
    }
}
