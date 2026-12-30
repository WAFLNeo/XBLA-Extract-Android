package dev.xbla.extract.core;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Writes files out of a package or ISO into a {@link Sink}.
 *
 * <p>Directories are only created for files that are actually written, so empty folders and
 * folders holding nothing but junk files never appear in the output — the same end state as the
 * desktop tool's post-extract cleanup.
 */
public final class Extractor {

    public static final class Options {
        public boolean skipJunk = true;
    }

    public interface Listener {
        void onPlan(int fileCount, long totalBytes);

        void onFile(String relPath, int index, int fileCount, long fileSize);

        void onBytes(long writtenThisFile, long bytesSoFar);

        boolean isCancelled();
    }

    public static final class Result {
        public int files;
        public long bytes;
        public boolean cancelled;
        public final List<String> failures = new ArrayList<>();
    }

    private static final int NOTIFY_INTERVAL = 256 * 1024;

    private Extractor() {
    }

    public static Result extractStfs(StfsPackage pkg, Set<Integer> selectedIds, Sink sink,
                                     Options options, Listener listener) throws IOException {
        List<StfsPackage.Entry> files = new ArrayList<>();
        long total = 0;
        for (StfsPackage.Entry entry : pkg.entries()) {
            if (entry.isDir) {
                continue;
            }
            if (selectedIds != null && !selectedIds.contains(entry.id)) {
                continue;
            }
            if (options.skipJunk && Names.isJunk(entry.name)) {
                continue;
            }
            files.add(entry);
            total += entry.size;
        }

        listener.onPlan(files.size(), total);
        Result result = new Result();
        int index = 0;
        for (StfsPackage.Entry entry : files) {
            if (listener.isCancelled()) {
                result.cancelled = true;
                break;
            }
            index++;
            listener.onFile(entry.path, index, files.size(), entry.size);
            ProgressOutputStream out = null;
            try {
                out = new ProgressOutputStream(sink.create(entry.path), listener, result.bytes);
                pkg.extractFile(entry, out);
                out.close();
                result.bytes += out.written();
                result.files++;
            } catch (IOException e) {
                result.failures.add(entry.path + ": " + e.getMessage());
                if (out != null) {
                    safeClose(out);
                    safeDelete(sink, entry.path);
                }
            }
        }
        return result;
    }

    public static Result extractXiso(XisoImage iso, Set<String> selectedPaths, Sink sink,
                                     Options options, Listener listener) throws IOException {
        List<XisoImage.Entry> files = new ArrayList<>();
        long total = 0;
        for (XisoImage.Entry entry : iso.list()) {
            if (entry.isDir) {
                continue;
            }
            if (selectedPaths != null && !selectedPaths.contains(entry.path)) {
                continue;
            }
            String name = entry.path.substring(entry.path.lastIndexOf('/') + 1);
            if (options.skipJunk && Names.isJunk(name)) {
                continue;
            }
            files.add(entry);
            total += entry.size;
        }

        listener.onPlan(files.size(), total);
        Result result = new Result();
        int index = 0;
        for (XisoImage.Entry entry : files) {
            if (listener.isCancelled()) {
                result.cancelled = true;
                break;
            }
            index++;
            listener.onFile(entry.path, index, files.size(), entry.size);
            ProgressOutputStream out = null;
            try {
                out = new ProgressOutputStream(sink.create(entry.path), listener, result.bytes);
                iso.extractFile(entry, out);
                out.close();
                result.bytes += out.written();
                result.files++;
            } catch (IOException e) {
                result.failures.add(entry.path + ": " + e.getMessage());
                if (out != null) {
                    safeClose(out);
                    safeDelete(sink, entry.path);
                }
            }
        }
        return result;
    }

    private static void safeDelete(Sink sink, String path) {
        try {
            sink.delete(path);
        } catch (IOException ignored) {
            // best effort
        }
    }

    private static void safeClose(OutputStream out) {
        if (out == null) {
            return;
        }
        try {
            out.close();
        } catch (IOException ignored) {
            // best effort
        }
    }

    private static final class ProgressOutputStream extends OutputStream {
        private final OutputStream delegate;
        private final Listener listener;
        private final long base;
        private long written;
        private long notified;

        ProgressOutputStream(OutputStream delegate, Listener listener, long base) {
            this.delegate = delegate;
            this.listener = listener;
            this.base = base;
        }

        long written() {
            return written;
        }

        @Override
        public void write(int b) throws IOException {
            delegate.write(b);
            written++;
            maybeNotify();
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            delegate.write(b, off, len);
            written += len;
            maybeNotify();
        }

        private void maybeNotify() {
            if (written - notified >= NOTIFY_INTERVAL) {
                notified = written;
                listener.onBytes(written, base + written);
            }
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }
    }
}
