package dev.xbla.extract.ui;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import dev.xbla.extract.core.FileRandomSource;
import dev.xbla.extract.core.RandomSource;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;

/**
 * Random access over a Storage Access Framework document.
 *
 * <p>Documents opened through SAF are usually seekable file descriptors. Providers that hand back
 * a pipe (some cloud providers) cannot seek, so the document is copied into the app cache first.
 */
final class DocSource implements RandomSource {

    interface CopyListener {
        void onCopying(long totalBytes);
    }

    private final ParcelFileDescriptor descriptor;
    private final FileInputStream stream;
    private final FileChannel channel;
    private final long size;

    private DocSource(ParcelFileDescriptor descriptor, FileInputStream stream, FileChannel channel,
                      long size) {
        this.descriptor = descriptor;
        this.stream = stream;
        this.channel = channel;
        this.size = size;
    }

    static RandomSource open(Context context, Uri uri, CopyListener listener) throws IOException {
        ContentResolver resolver = context.getContentResolver();
        ParcelFileDescriptor descriptor = resolver.openFileDescriptor(uri, "r");
        if (descriptor == null) {
            throw new IOException("Cannot open the selected file");
        }
        long statSize = descriptor.getStatSize();
        FileInputStream stream = new FileInputStream(descriptor.getFileDescriptor());
        FileChannel channel = stream.getChannel();
        if (statSize >= 0) {
            DocSource source = new DocSource(descriptor, stream, channel, statSize);
            try {
                byte[] probe = new byte[4];
                int probeLen = (int) Math.min(4, statSize);
                source.readFully(0, probe, 0, probeLen);
                source.readFully(0, probe, 0, probeLen);
                return source;
            } catch (IOException ignored) {
                // not seekable, fall through to a cached copy
            }
        }
        closeQuietly(descriptor, stream);
        File cached = new File(context.getCacheDir(), cacheName(uri));
        if (!cached.isFile() || statSize < 0 || cached.length() != statSize) {
            copy(resolver, uri, cached, statSize, listener);
        }
        return new FileRandomSource(cached);
    }

    private static String cacheName(Uri uri) {
        return "source-" + Integer.toHexString(uri.toString().hashCode()) + ".bin";
    }

    private static void copy(ContentResolver resolver, Uri uri, File target, long total,
                             CopyListener listener) throws IOException {
        if (listener != null) {
            listener.onCopying(total);
        }
        File temp = new File(target.getPath() + ".part");
        try (InputStream in = resolver.openInputStream(uri);
             OutputStream out = new FileOutputStream(temp)) {
            if (in == null) {
                throw new IOException("Cannot read the selected file");
            }
            byte[] buffer = new byte[1 << 20];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        }
        if (target.exists() && !target.delete()) {
            throw new IOException("Cannot replace the cached copy of the file");
        }
        if (!temp.renameTo(target)) {
            throw new IOException("Cannot store a working copy of the file");
        }
    }

    private static void closeQuietly(ParcelFileDescriptor descriptor, FileInputStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
            // best effort
        }
        try {
            descriptor.close();
        } catch (IOException ignored) {
            // best effort
        }
    }

    @Override
    public long size() {
        return size;
    }

    @Override
    public void readFully(long pos, byte[] buf, int off, int len) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(buf, off, len);
        long position = pos;
        while (buffer.hasRemaining()) {
            int read = channel.read(buffer, position);
            if (read < 0) {
                throw new IOException("Unexpected end of file at " + position);
            }
            position += read;
        }
    }

    @Override
    public void close() {
        closeQuietly(descriptor, stream);
    }
}
