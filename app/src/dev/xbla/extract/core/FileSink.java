package dev.xbla.extract.core;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public final class FileSink implements Sink {

    private final File root;

    public FileSink(File root) {
        this.root = root;
    }

    private File resolve(String rel) {
        return new File(root, rel);
    }

    @Override
    public OutputStream create(String fileRelPath) throws IOException {
        File file = resolve(fileRelPath);
        File parent = file.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            throw new IOException("Cannot create directory: " + parent);
        }
        return new FileOutputStream(file);
    }

    @Override
    public void delete(String fileRelPath) {
        //noinspection ResultOfMethodCallIgnored
        resolve(fileRelPath).delete();
    }

    @Override
    public void close() {
    }
}
