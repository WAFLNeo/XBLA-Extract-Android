package dev.xbla.extract.core;

import java.io.Closeable;
import java.io.IOException;

/** Random-access read-only view of a package or ISO image. */
public interface RandomSource extends Closeable {

    long size() throws IOException;

    /** Reads exactly {@code len} bytes at {@code pos}. */
    void readFully(long pos, byte[] buf, int off, int len) throws IOException;
}
