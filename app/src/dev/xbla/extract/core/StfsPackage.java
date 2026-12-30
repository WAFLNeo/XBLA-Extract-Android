package dev.xbla.extract.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Xbox 360 STFS container (LIVE / PIRS / CON).
 *
 * <p>Ported from extract360.py by Rene Ladan (2-clause BSD); block layout follows wxPirs.
 */
public final class StfsPackage {

    private static final int MIN_SIZE = 0xD000;
    private static final int BLOCK = 0x1000;

    public static final class Entry implements Item {
        public final int id;
        public final String name;
        public final String path;
        public final long size;
        public final boolean isDir;
        public final long startCluster;

        Entry(int id, String name, String path, long size, boolean isDir, long startCluster) {
            this.id = id;
            this.name = name;
            this.path = path;
            this.size = size;
            this.isDir = isDir;
            this.startCluster = startCluster;
        }

        @Override
        public String path() {
            return path;
        }

        @Override
        public long size() {
            return size;
        }

        @Override
        public boolean isDir() {
            return isDir;
        }
    }

    private final RandomSource src;
    private final String magic;
    private final long dataStart;
    private final int hashOffset;
    private final List<Entry> entries;

    private StfsPackage(RandomSource src, String magic, long dataStart, int hashOffset, List<Entry> entries) {
        this.src = src;
        this.magic = magic;
        this.dataStart = dataStart;
        this.hashOffset = hashOffset;
        this.entries = entries;
    }

    public String magic() {
        return magic;
    }

    public List<Entry> entries() {
        return entries;
    }

    public static boolean looksLikeStfs(byte[] firstBytes, int len) {
        if (len < 4) {
            return false;
        }
        String m = ascii(firstBytes, 0, 4);
        return "LIVE".equals(m) || "PIRS".equals(m) || "CON ".equals(m);
    }

    public static StfsPackage open(RandomSource src) throws IOException {
        long fileSize = src.size();
        byte[] head = new byte[4];
        src.readFully(0, head, 0, 4);
        String magic = ascii(head, 0, 4);
        if (!"LIVE".equals(magic) && !"PIRS".equals(magic) && !"CON ".equals(magic)) {
            throw new IOException("Not a LIVE/PIRS/CON file: " + magic);
        }
        if (fileSize < MIN_SIZE) {
            throw new IOException("File too small: " + fileSize + " bytes (need at least " + MIN_SIZE + ")");
        }

        byte[] pair = new byte[2];
        src.readFully(0xC032, pair, 0, 2);
        int pathIndicator = u16be(pair, 0);
        long start = pathIndicator == 0xFFFF ? 0xC000 : 0xD000;
        int offset = start == 0xC000 ? 0x1000 : 0x2000;

        src.readFully(start + 0x2F, pair, 0, 2);
        int firstCluster = u16le(pair, 0);
        int blocks = Math.max(firstCluster, 16);

        byte[] table = new byte[BLOCK * blocks];
        int available = (int) Math.max(0, Math.min(table.length, fileSize - start));
        if (available > 0) {
            src.readFully(start, table, 0, available);
        }

        List<Entry> entries = new ArrayList<>();
        Map<Integer, String> paths = new HashMap<>();
        paths.put(0xFFFF, "");

        int slots = table.length / 64;
        for (int i = 0; i < slots; i++) {
            int base = i * 64;
            int nameLenFlags = table[base + 40] & 0xFF;
            int nameLen = nameLenFlags & 0x3F;
            boolean isDir = (nameLenFlags & 0x80) != 0;

            if (nameLen == 0) {
                break;
            }
            if (nameLen > 40) {
                continue;
            }

            String name = ascii(table, base, nameLen);
            long startCluster = u16le(table, base + 47) + ((long) (table[base + 49] & 0xFF) << 16);
            int parentIndex = u16be(table, base + 50);
            long fileLen = u32be(table, base + 52);

            String parent = paths.get(parentIndex);
            if (parent == null) {
                parent = "";
            }

            if (isDir) {
                String dirPath = parent + name + "/";
                paths.put(i, dirPath);
                entries.add(new Entry(i, name, dirPath, 0, true, 0));
            } else {
                entries.add(new Entry(i, name, parent + name, fileLen, false, startCluster));
            }
        }

        return new StfsPackage(src, magic, start, offset, entries);
    }

    /** Real offset delta contributed by the hash tables preceding a block (wxPirs algorithm). */
    static long clusterOffset(long startCluster, int hashOffset) {
        long result = 0;
        while (startCluster >= 170) {
            startCluster /= 170;
            result += (startCluster + 1) * hashOffset;
        }
        return result;
    }

    public void extractFile(Entry entry, OutputStream out) throws IOException {
        byte[] buffer = new byte[BLOCK];
        long blockAddress = entry.startCluster * BLOCK + dataStart;
        long remaining = entry.size;
        long cluster = entry.startCluster;

        while (remaining > 0) {
            long realStart = blockAddress + clusterOffset(cluster, hashOffset);
            int chunk = (int) Math.min(BLOCK, remaining);
            src.readFully(realStart, buffer, 0, chunk);
            out.write(buffer, 0, chunk);
            cluster++;
            blockAddress += BLOCK;
            remaining -= chunk;
        }
    }

    public byte[] readFile(Entry entry, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream((int) Math.min(entry.size, limit));
        extractFile(entry, new LimitedOutputStream(out, limit));
        return out.toByteArray();
    }

    /** Game title from ArcadeInfo.xml, else the longest ASCII run in the header block. */
    public String gameName() {
        for (Entry e : entries) {
            if (!e.isDir && "ArcadeInfo.xml".equalsIgnoreCase(e.name)) {
                try {
                    String name = Names.parseArcadeName(readFile(e, 1 << 20));
                    if (name != null && !name.isEmpty()) {
                        return name;
                    }
                } catch (IOException ignored) {
                    // fall through to the header scan
                }
                break;
            }
        }
        try {
            byte[] header = new byte[0xD00 - 0x300];
            src.readFully(0x300, header, 0, header.length);
            return Names.longestAsciiWord(header);
        } catch (IOException e) {
            return null;
        }
    }

    private static final class LimitedOutputStream extends OutputStream {
        private final OutputStream delegate;
        private int left;

        LimitedOutputStream(OutputStream delegate, int limit) {
            this.delegate = delegate;
            this.left = limit;
        }

        @Override
        public void write(int b) throws IOException {
            if (left > 0) {
                delegate.write(b);
                left--;
            }
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            int n = Math.min(len, left);
            if (n > 0) {
                delegate.write(b, off, n);
                left -= n;
            }
        }
    }

    static String ascii(byte[] data, int off, int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            int c = data[off + i] & 0xFF;
            sb.append(c < 0x80 ? (char) c : '?');
        }
        return sb.toString();
    }

    static int u16be(byte[] d, int off) {
        return ((d[off] & 0xFF) << 8) | (d[off + 1] & 0xFF);
    }

    static int u16le(byte[] d, int off) {
        return (d[off] & 0xFF) | ((d[off + 1] & 0xFF) << 8);
    }

    static long u32be(byte[] d, int off) {
        return ((long) (d[off] & 0xFF) << 24)
                | ((long) (d[off + 1] & 0xFF) << 16)
                | ((long) (d[off + 2] & 0xFF) << 8)
                | (d[off + 3] & 0xFF);
    }

    static long u32le(byte[] d, int off) {
        return (d[off] & 0xFF)
                | ((long) (d[off + 1] & 0xFF) << 8)
                | ((long) (d[off + 2] & 0xFF) << 16)
                | ((long) (d[off + 3] & 0xFF) << 24);
    }
}
