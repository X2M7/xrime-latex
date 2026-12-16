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
            + "\\setlength{\\abovedisplayshortskip}{4pt}\\setlength{\\belowdisplayshortskip}{4pt}\n";
    // A newline protects the closing commands from a final TeX comment.
    private static final String ARTICLE_SUFFIX = "\n\\end{minipage}}";

    // dvisvgm crops to ink. A short left-aligned line followed by a display
    // therefore used to lose only the right margin of the 18 cm minipage.
    // Typeset once. Scan a copy of the vertical list to measure natural widths,
    // then fit text and center display boxes to the widest visible line. Keep
    // the original paragraph breaks, vertical spacing and TeX counters.
    // e-TeX node types: 1 hbox, 11 glue, 12 kern, 13 penalty, -1 empty.
    // Unknown material or a full-width line keeps the complete original box.
    private static final String FIT_DISPLAYS =
            "\n"
            + "\\par}\n"
            + "\\def\\xrScan{\\dimen0=0pt\\count0=1\n"
            + "  \\loop\n"
            + "    \\ifnum\\lastnodetype=1\n"
            + "      \\setbox0=\\lastbox\\xrLine\\dimen0=0pt\n"
            + "    \\else\\ifnum\\lastnodetype=11\n"
            + "      \\advance\\dimen0 by\\lastskip\\unskip\n"
            + "    \\else\\ifnum\\lastnodetype=12\n"
            + "      \\advance\\dimen0 by\\lastkern\\unkern\n"
            + "    \\else\\ifnum\\lastnodetype=13\n"
            + "      \\unpenalty\n"
            + "    \\else\\count0=0\n"
            + "    \\fi\\fi\\fi\\fi\n"
            + "  \\ifnum\\count0=1\\repeat}\n"
            + "\\setbox6=\\vbox{\\unvcopy2\\dimen2=0pt\n"
            + "  \\def\\xrLine{\\setbox0=\\hbox{\\unhbox0}%\n"
            + "    \\ifdim\\wd0>\\dimen2 \\dimen2=\\wd0 \\fi}\n"
            + "  \\xrScan\n"
            + "  \\ifnum\\lastnodetype=-1 \\hbox to\\dimen2{\\hss}\\else\\hbox to\\hsize{\\hss}\\fi}\n"
            + "\\ifdim\\wd6<\\hsize\n"
            + "  \\vbox{\\unvbox2\\setbox4=\\vbox{}%\n"
            + "    \\def\\xrLine{\\setbox4=\\vbox{%\n"
            + "      \\ifdim\\wd0=\\hsize\\hbox to\\wd6{\\unhbox0}%\n"
            + "      \\else\\hbox to\\wd6{\\hss\\box0\\hss}\\fi\n"
            + "      \\kern\\dimen0\\unvbox4}}%\n"
            + "    \\xrScan\\box4}%\n"
            + "\\else\\box2\\fi\n";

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

    static byte[] compressedArticle(String input, RenderFormat format, boolean reduced) throws IOException {
        String text = checked(input, ARTICLE_LIMIT).replace("\r\n", "\n").replace('\r', '\n');
        String scale = articleScale(text, format, reduced);
        // Tagged displays and AMS alignments position their own equation numbers
        // and alignment columns. Leave their boxes intact.
        boolean align = text.contains("\\begin{align*}");
        boolean gather = text.contains("\\begin{gather*}");
        if ((text.contains("\\[") || text.contains("$$") || text.contains("\\begin{equation*}")
                || text.contains("\\begin{displaymath}") || align || gather)
                && !text.contains("\\begin{equation}") && !text.contains("\\tag")
                && !text.contains("\\begin{align}") && !text.contains("\\begin{gather}")
                && !text.contains("\\begin{multline")) {
            // The unnumbered AMS environments insert fixed tab stops. Use their
            // natural-width counterparts inside a display, preserving the input.
            String setup = "";
            if (align) setup += "\\renewenvironment{align*}{\\[\\begin{aligned}}{\\end{aligned}\\]}\n";
            if (gather) setup += "\\renewenvironment{gather*}{\\[\\begin{gathered}}{\\end{gathered}\\]}\n";
            text = setup + "\\setbox2=\\vbox{\\noindent " + text + FIT_DISPLAYS;
        } else {
            text = "\\noindent " + text;
        }
        return deflate("\\scalebox{" + scale + "}{" + ARTICLE_PREFIX + text + ARTICLE_SUFFIX);
    }

    private static String articleScale(String text, RenderFormat format, boolean reduced) {
        // Around 46 Chinese characters fit in 18 cm. Estimate before requesting
        // the image, since the exact line count depends on TeX typesetting.
        int rows = text.length() / 46;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') rows++;
        }
        // The JPEG converter has a higher DPI, but SVG widths can be unitless.
        // Increase TeX scale as well so short messages gain real detail.
        if (format == RenderFormat.JPEG) {
            if (rows > 100) return reduced ? "0.9" : "1.6";
            if (rows > 60) return reduced ? "1" : "1.8";
            if (rows > 30) return reduced ? "1.25" : "2";
            if (rows > 12) return reduced ? "1.5" : "2.5";
            return reduced ? "2" : "4";
        }
        if (rows > 100) return reduced ? "0.8" : "1";
        if (rows > 60) return reduced ? "0.9" : "1.25";
        return reduced ? "1" : "1.6";
    }

    // /jpgb/ and /pngb/ expect raw DEFLATE with no zlib header.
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
