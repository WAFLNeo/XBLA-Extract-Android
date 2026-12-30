package dev.xbla.extract.core;

import java.io.Closeable;
import java.io.IOException;
import java.io.OutputStream;

/** Destination for extracted files. Paths are relative and use '/' separators. */
public interface Sink extends Closeable {

    /** Creates (or truncates) the file and returns a stream to write it. */
    OutputStream create(String fileRelPath) throws IOException;

    void delete(String fileRelPath) throws IOException;
}
