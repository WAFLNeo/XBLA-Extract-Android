package dev.xbla.extract.core;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

public final class FileRandomSource implements RandomSource {

    private final RandomAccessFile raf;

    public FileRandomSource(File file) throws IOException {
        this.raf = new RandomAccessFile(file, "r");
    }

    @Override
    public long size() throws IOException {
        return raf.length();
    }

    @Override
    public void readFully(long pos, byte[] buf, int off, int len) throws IOException {
        raf.seek(pos);
        raf.readFully(buf, off, len);
    }

    @Override
    public void close() throws IOException {
        raf.close();
    }
}
