package com.x2m7.xrime.latex;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;

final class RenderRequest {
    private static final int FORMULA_LIMIT = 512;
    private static final int ARTICLE_LIMIT = 4096;
    // Base64url expands 6000 bytes to 8000 ASCII characters. Leave room for the
    // request path and HTTP framing within an 8 KiB request line.
    private static final int MAX_COMPRESSED_BYTES = 6000;

    // The service already supplies the document, CJK fonts and a tight ink crop.
    // No invisible glyphs, fixed-height page, or trailing paragraph to force margins.
    private static final String ARTICLE_PREFIX =
            "\\begin{minipage}{18cm}\n"
            + "\\raggedright\\setlength{\\parindent}{0pt}\\setlength{\\parskip}{4pt}\n"
            + "\\setlength{\\abovedisplayskip}{4pt}\\setlength{\\belowdisplayskip}{4pt}\n"
            + "\\setlength{\\abovedisplayshortskip}{4pt}\\setlength{\\belowdisplayshortskip}{4pt}\n"
            + "\\noindent ";
    // A newline protects the closing commands from a final TeX comment.
    private static final String ARTICLE_SUFFIX = "\n\\end{minipage}}";

    private RenderRequest() {}

    private static String checked(String input, int limit) {
        if (input == null || input.length() > limit || !StandardCharsets.UTF_8.newEncoder().canEncode(input)) {
            throw new IllegalArgumentException("Invalid source");
        }
        for (int i = 0; i < input.length(); i++) {
            char ch = input.charAt(i);
            if (Character.isISOControl(ch) && ch != '\n' && ch != '\r' && ch != '\t') {
                throw new IllegalArgumentException("Invalid control character");
            }
        }
        String text = input.trim();
        if (text.isEmpty()) throw new IllegalArgumentException("Empty source");
        return text;
    }

    // Keep convenience delimiters exclusive to formula mode. An article may start
    // and end with two entirely different inline formulas.
    static String expression(String input) {
        String text = checked(input, FORMULA_LIMIT);
        if ((text.startsWith("$$") && text.endsWith("$$") && text.length() >= 4)
                || (text.startsWith("\\[") && text.endsWith("\\]"))
                || (text.startsWith("\\(") && text.endsWith("\\)"))) {
            text = text.substring(2, text.length() - 2).trim();
        } else if (text.startsWith("$") && text.endsWith("$") && text.length() >= 2) {
            text = text.substring(1, text.length() - 1).trim();
        }
        if (text.isEmpty() || "$".equals(text)) throw new IllegalArgumentException("Invalid formula");
        return text;
    }

    static byte[] compressed(String input) throws IOException {
        return deflate("\\scalebox{3}{$\\displaystyle " + expression(input) + "\n$}");
    }

    static byte[] compressedArticle(String input, boolean reduced) throws IOException {
        String text = checked(input, ARTICLE_LIMIT).replace("\r\n", "\n").replace('\r', '\n');
        String scale = articleScale(text, reduced);
        return deflate("\\scalebox{" + scale + "}{" + ARTICLE_PREFIX + text + ARTICLE_SUFFIX);
    }

    private static String articleScale(String text, boolean reduced) {
        // Around 46 Chinese characters fit in 18 cm. Estimate before requesting
        // the image, since the exact line count depends on TeX typesetting.
        int rows = text.length() / 46;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') rows++;
        }
        if (rows > 100) return reduced ? "0.8" : "1";
        if (rows > 60) return reduced ? "0.9" : "1.25";
        return reduced ? "1" : "1.6";
    }

    // /pngb/ expects raw DEFLATE with no zlib header.
    private static byte[] deflate(String source) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        Deflater deflater = new Deflater(Deflater.DEFAULT_COMPRESSION, true);
        try (DeflaterOutputStream stream = new DeflaterOutputStream(buffer, deflater)) {
            stream.write(source.getBytes(StandardCharsets.UTF_8));
        } finally {
            deflater.end();
        }
        if (buffer.size() > MAX_COMPRESSED_BYTES) throw new IOException("Request too large");
        return buffer.toByteArray();
    }
}
