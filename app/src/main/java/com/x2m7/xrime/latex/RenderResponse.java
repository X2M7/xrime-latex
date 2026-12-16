package com.x2m7.xrime.latex;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;

final class RenderResponse {
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_PIXELS = 4_000_000;

    /** Only this failure can be retried by reducing the article scale. */
    static final class ImageTooLarge extends IOException {
        ImageTooLarge() { super("Image too large"); }
    }

    private RenderResponse() {}

    static byte[] read(HttpURLConnection connection, Runnable checkCanceled) throws IOException {
        checkCanceled.run();
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new IOException("Render failed");
        }
        String type = connection.getContentType();
        int length = connection.getContentLength();
        if (type == null || !"image/png".equalsIgnoreCase(type.split(";", 2)[0].trim())) {
            throw new IOException("Invalid image response");
        }

        if (length > MAX_BYTES) throw new ImageTooLarge();

        ByteArrayOutputStream image = new ByteArrayOutputStream();
        try (InputStream stream = connection.getInputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                checkCanceled.run();
                if (image.size() + n > MAX_BYTES) throw new ImageTooLarge();
                image.write(buffer, 0, n);
            }
        }
        if (length >= 0 && length != image.size()) throw new IOException("Truncated image");
        byte[] bytes = image.toByteArray();
        checkBounds(bytes);
        return bytes;
    }

    // Check the PNG envelope and pixel budget before crossing IPC. xrime decodes the image.
    static void checkBounds(byte[] bytes) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(bytes);
        if (bytes.length < 57 || bytes.length > MAX_BYTES
                || header.getLong() != 0x89504e470d0a1a0aL
                || header.getInt() != 13 || header.getInt() != 0x49484452 // IHDR
                || header.getInt(bytes.length - 12) != 0
                || header.getLong(bytes.length - 8) != 0x49454e44ae426082L) { // IEND
            throw new IOException("Invalid PNG");
        }
        int width = header.getInt();
        int height = header.getInt();
        if (width <= 0 || height <= 0) {
            throw new IOException("Invalid image dimensions");
        }
        if ((long) width * height > MAX_PIXELS) throw new ImageTooLarge();
    }
}
