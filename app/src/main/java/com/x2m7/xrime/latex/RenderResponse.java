package com.x2m7.xrime.latex;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;

final class RenderResponse {
    /** Only this failure can be retried by reducing the article scale. */
    static final class ImageTooLarge extends IOException {
        ImageTooLarge() { super("Image too large"); }
    }

    private RenderResponse() {}

    static byte[] read(HttpURLConnection connection, RenderFormat format, Runnable checkCanceled)
            throws IOException {
        checkCanceled.run();
        if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
            throw new IOException("Render failed");
        }
        String type = connection.getContentType();
        int length = connection.getContentLength();
        if (type == null || !format.mime.equalsIgnoreCase(type.split(";", 2)[0].trim())) {
            throw new IOException("Invalid image response");
        }

        if (length > format.maxBytes) throw new ImageTooLarge();

        ByteArrayOutputStream image = new ByteArrayOutputStream();
        try (InputStream stream = connection.getInputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = stream.read(buffer)) != -1) {
                checkCanceled.run();
                if (image.size() + n > format.maxBytes) throw new ImageTooLarge();
                image.write(buffer, 0, n);
            }
        }
        if (length >= 0 && length != image.size()) throw new IOException("Truncated image");
        byte[] bytes = image.toByteArray();
        if (format == RenderFormat.JPEG) checkJpeg(bytes);
        else checkPng(bytes);
        return bytes;
    }

    // Check the PNG envelope and pixel budget before crossing IPC. xrime decodes the image.
    private static void checkPng(byte[] bytes) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(bytes);
        if (bytes.length < 57
                || header.getLong() != 0x89504e470d0a1a0aL
                || header.getInt() != 13 || header.getInt() != 0x49484452 // IHDR
                || header.getInt(bytes.length - 12) != 0
                || header.getLong(bytes.length - 8) != 0x49454e44ae426082L) { // IEND
            throw new IOException("Invalid PNG");
        }
        checkSize(header.getInt(), header.getInt(), RenderFormat.PNG);
    }

    // The renderer returns a baseline or progressive JPEG. Skip metadata by declared
    // segment length. Never scan pixel data for marker bytes or decode bitmaps here.
    private static void checkJpeg(byte[] bytes) throws IOException {
        ByteBuffer header = ByteBuffer.wrap(bytes);
        int end = bytes.length - 2;
        if (end < 2 || header.getChar() != 0xffd8 || header.getChar(end) != 0xffd9) {
            throw new IOException("Invalid JPEG");
        }
        int width = 0, height = 0;
        while (header.position() + 4 <= end) {
            int marker = header.getChar();
            int position = header.position();
            int size = header.getChar();
            if (marker < 0xff01 || size < 2 || position + size > end) break;
            if (marker == 0xffc0 || marker == 0xffc2) { // SOF0, SOF2
                if (size < 11 || width != 0 || header.get() != 8) break;
                height = header.getChar();
                width = header.getChar();
                int channels = header.get() & 0xff;
                if (width == 0 || height == 0 || size != 8 + 3 * channels) break;
            } else if (marker == 0xffda) { // SOS
                if (width == 0 || size < 8 || position + size == end) break;
                checkSize(width, height, RenderFormat.JPEG);
                return;
            }
            header.position(position + size);
        }
        throw new IOException("Invalid JPEG header");
    }

    private static void checkSize(int width, int height, RenderFormat format) throws IOException {
        if (width <= 0 || height <= 0) {
            throw new IOException("Invalid image dimensions");
        }
        if ((long) width * height > format.maxPixels) throw new ImageTooLarge();
    }
}
