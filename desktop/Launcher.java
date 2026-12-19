package com.x2m7.xrime.latex;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

final class Launcher implements AutoCloseable {
    private final Path ready, open;
    private final FileChannel channel;
    private final FileLock lock;

    Launcher(Path dir) throws IOException {
        ready = dir.resolve(".xrime-latex-ready");
        open = dir.resolve(".xrime-latex-open");
        channel = FileChannel.open(dir.resolve(".xrime-latex-lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        lock = channel.tryLock();
        if (lock == null) {
            channel.close();
            throw new IOException("Already running");
        }
        try {
            Files.deleteIfExists(open);
            Files.deleteIfExists(ready);
            Files.createFile(ready);
        } catch (IOException ex) {
            channel.close();
            throw ex;
        }
    }

    synchronized boolean poll() throws IOException {
        if (!lock.isValid() || !Files.deleteIfExists(open)) return false;
        Files.createFile(ready);
        return true;
    }

    public synchronized void close() throws IOException {
        try {
            Files.deleteIfExists(ready);
            Files.deleteIfExists(open);
        } finally {
            channel.close();
        }
    }
}
