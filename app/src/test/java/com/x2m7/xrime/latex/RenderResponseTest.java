package com.x2m7.xrime.latex;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.CancellationException;

import org.junit.Test;

public class RenderResponseTest {
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");

    private static class Reply extends HttpURLConnection {
        byte[] body = PNG;
        int length = -1;
        String type = "image/png";
        int status = 200;
        boolean started;

        Reply() { super(null); }

        @Override public void connect() {}
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public int getResponseCode() { return status; }
        @Override public String getContentType() { return type; }
        @Override public int getContentLength() { return length; }
        @Override public InputStream getInputStream() {
            started = true;
            return new ByteArrayInputStream(body);
        }

        byte[] read() throws IOException { return RenderResponse.read(this, () -> {}); }
    }

    @Test public void acceptsPngWithOptionalContentLength() throws Exception {
        Reply reply = new Reply();
        assertArrayEquals(PNG, reply.read());
        reply.type = "Image/PNG; charset=binary";
        reply.length = PNG.length;
        assertArrayEquals(PNG, reply.read());
    }

    @Test public void rejectsRedirectsServerErrorsAndWrongMediaTypes() {
        Reply reply = new Reply();
        for (int status : new int[]{204, 302, 400, 503}) {
            reply.status = status;
            assertThrows(IOException.class, reply::read);
        }
        reply.status = 200;
        for (String type : new String[]{null, "text/html", "image/png+xml", "image/jpeg"}) {
            reply.type = type;
            assertThrows(IOException.class, reply::read);
        }
    }

    @Test public void rejectsExcessiveBytesEvenWithoutLength() {
        Reply reply = new Reply();
        reply.length = 2 * 1024 * 1024 + 1;
        assertThrows(RenderResponse.ImageTooLarge.class, reply::read);
        reply.body = new byte[reply.length];
        reply.length = -1;
        assertThrows(RenderResponse.ImageTooLarge.class, reply::read);
    }

    @Test public void rejectsDisguisedAndTruncatedImage() {
        Reply reply = new Reply();
        reply.length = PNG.length + 1;
        assertThrows(IOException.class, reply::read);
        reply.length = -1;
        for (byte[] data : new byte[][]{new byte[0], new byte[128], Arrays.copyOf(PNG, PNG.length - 1)}) {
            reply.body = data;
            assertThrows(IOException.class, reply::read);
        }
    }

    @Test public void rejectsExcessiveAndOverflowingPixelCounts() {
        Reply reply = new Reply();
        reply.body = PNG.clone();
        for (int dimension : new int[]{0, -1, 2001, 65536, Integer.MAX_VALUE}) {
            ByteBuffer.wrap(reply.body).putInt(16, dimension).putInt(20, dimension);
            assertThrows(IOException.class, reply::read);
        }
    }

    @Test public void onlyLargeImagesQualifyForSmallerRendering() {
        Reply reply = new Reply();
        reply.body = PNG.clone();
        ByteBuffer.wrap(reply.body).putInt(16, 2000).putInt(20, 2001);
        assertThrows(RenderResponse.ImageTooLarge.class, reply::read);
        reply.status = 500;
        assertEquals(IOException.class, assertThrows(IOException.class, reply::read).getClass());
    }

    @Test public void honorsCancellationWhileReading() {
        Reply reply = new Reply();
        assertThrows(CancellationException.class, () -> RenderResponse.read(reply, () -> {
            if (reply.started) throw new CancellationException();
        }));
    }
}
