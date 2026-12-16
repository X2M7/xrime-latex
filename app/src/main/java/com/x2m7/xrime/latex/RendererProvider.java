package com.x2m7.xrime.latex;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.pm.PackageManager;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.os.ParcelFileDescriptor;
import android.os.Process;
import android.util.Base64;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URL;
import java.util.concurrent.Semaphore;

import javax.net.ssl.HttpsURLConnection;

/** Read-only, signed xrime IPC. Never put the formula in a content URI or exception. */
public final class RendererProvider extends ContentProvider {
    private static final Uri RENDER = Uri.parse("content://com.x2m7.xrime.latex.renderer/v1/render");
    private final Semaphore slots = new Semaphore(2);

    @Override public boolean onCreate() { return true; }

    @Override public String getType(Uri uri) {
        return RENDER.equals(uri) ? RenderFormat.PNG.mime : null;
    }

    @Override public String[] getStreamTypes(Uri uri, String filter) {
        if (!RENDER.equals(uri)) return null;
        if ("image/*".equals(filter) || "*/*".equals(filter)) {
            return new String[]{RenderFormat.JPEG.mime, RenderFormat.PNG.mime};
        }
        return RenderFormat.forMime(filter) != null ? new String[]{filter} : null;
    }

    private void checkCaller() {
        PackageManager pm = getContext().getPackageManager();
        int uid = Binder.getCallingUid();
        try {
            if (pm.getApplicationInfo("com.x2m7.xrime", 0).uid == uid
                    && pm.checkSignatures(Process.myUid(), uid) == PackageManager.SIGNATURE_MATCH) {
                return;
            }
        } catch (PackageManager.NameNotFoundException ignored) {
            // The host may have been uninstalled.
        }
        throw new SecurityException("Only the matching xrime host may render");
    }

    @Override public AssetFileDescriptor openTypedAssetFile(Uri uri, String mime, Bundle opts)
            throws FileNotFoundException {
        return openTypedAssetFile(uri, mime, opts, null);
    }

    @Override public AssetFileDescriptor openTypedAssetFile(
            Uri uri, String mime, Bundle opts, CancellationSignal signal) throws FileNotFoundException {
        checkCaller();
        RenderFormat format = RenderFormat.forMime(mime);
        if (!RENDER.equals(uri) || format == null || opts == null) {
            throw new FileNotFoundException("Unsupported render request");
        }
        CancellationSignal cancellation = signal == null ? new CancellationSignal() : signal;
        cancellation.throwIfCanceled();
        if (!slots.tryAcquire()) throw new FileNotFoundException("Renderer busy");
        long identity = Binder.clearCallingIdentity();
        try {
            // Complete the request before returning the pipe. The client's CancellationSignal
            // is connected to the provider only while openTypedAssetFile is in progress.
            byte[] image = render(opts.getString("formula"), opts.getBoolean("article", false),
                    format, cancellation);
            cancellation.throwIfCanceled();
            ParcelFileDescriptor pipe = openPipeHelper(uri, format.mime, null, image,
                    (writeEnd, ignoredUri, ignoredType, ignoredOptions, bytes) -> {
                        try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(writeEnd)) {
                            out.write(bytes);
                        } catch (IOException ignored) {
                            // The editor or its preview was closed.
                        }
                    });
            return new AssetFileDescriptor(pipe, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
        } catch (OperationCanceledException canceled) {
            throw canceled;
        } catch (IOException | RuntimeException failure) {
            cancellation.throwIfCanceled();
            // HTTP exception messages can contain the encoded formula.
            throw new FileNotFoundException("Unable to render formula");
        } finally {
            Binder.restoreCallingIdentity(identity);
            slots.release();
        }
    }

    private static byte[] render(String source, boolean article, RenderFormat format,
                                 CancellationSignal signal) throws IOException {
        if (!article) return download(RenderRequest.compressed(source), format, signal);
        try {
            return download(RenderRequest.compressedArticle(source, format, false), format, signal);
        } catch (RenderResponse.ImageTooLarge tooLarge) {
            signal.throwIfCanceled();
            return download(RenderRequest.compressedArticle(source, format, true), format, signal);
        }
    }

    private static byte[] download(byte[] compressed, RenderFormat format,
                                   CancellationSignal signal) throws IOException {
        signal.throwIfCanceled();
        String path = Base64.encodeToString(compressed,
                Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
        HttpsURLConnection connection = (HttpsURLConnection) new URL(format.endpoint + path).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(10000);
        connection.setUseCaches(false);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", format.mime);
        signal.setOnCancelListener(connection::disconnect);
        try {
            return RenderResponse.read(connection, format, signal::throwIfCanceled);
        } finally {
            signal.setOnCancelListener(null);
            connection.disconnect();
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] args, String sortOrder) {
        throw new UnsupportedOperationException();
    }

    @Override public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override public int delete(Uri uri, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) {
        throw new UnsupportedOperationException();
    }
}
