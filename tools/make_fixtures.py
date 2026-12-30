#!/usr/bin/env python3
"""Builds test fixtures for the Java port: a synthetic STFS package and an XISO image."""
import os
import struct
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
REF = os.path.join(HERE, "..", "reference")
OUT = os.path.join(HERE, "fixtures")

CLUSTER = 0x1000
TABLE_START = 0xC000


def entry(name, *, is_dir=False, start_cluster=0, clusters=0, parent=0xFFFF, size=0, contig=True):
    raw = bytearray(64)
    nb = name.encode("ascii")
    raw[0:len(nb)] = nb
    flags = len(nb) | (0x80 if is_dir else 0) | (0x40 if contig else 0)
    raw[40] = flags
    struct.pack_into("<H", raw, 41, clusters & 0xFFFF)
    raw[43] = (clusters >> 16) & 0xFF
    struct.pack_into("<H", raw, 44, clusters & 0xFFFF)
    raw[46] = (clusters >> 16) & 0xFF
    struct.pack_into("<H", raw, 47, start_cluster & 0xFFFF)
    raw[49] = (start_cluster >> 16) & 0xFF
    struct.pack_into(">H", raw, 50, parent)
    struct.pack_into(">I", raw, 52, size)
    struct.pack_into(">I", raw, 56, 0x12345678)
    struct.pack_into(">I", raw, 60, 0x12345678)
    return bytes(raw)


def build_stfs(path, with_arcade=True, live=False):
    big = bytes((i * 7) & 0xFF for i in range(0x3000))
    xex = b"XEX2" + bytes(range(256)) * 8
    arcade = (b"<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
              b"<ArcadeInfo><Name>Test Arcade Title</Name><TitleId>584108A4</TitleId></ArcadeInfo>")
    png = b"\x89PNG\r\n\x1a\n" + bytes(500)
    thumbs = b"junk"
    extra = b"no arcade info here"

    # Slot 0 of the file table doubles as the volume descriptor for the reference parser:
    # its start-cluster field is read as the file-table block count (1) and its parent
    # field must be 0xFFFF so the parser picks data start 0xC000 with hash offset 0x1000.
    entries = [
        entry("Content", is_dir=True, start_cluster=1),
        entry("0000000000000000", is_dir=True, parent=0),
        entry("000D0000", is_dir=True, parent=1),
        entry("default.xex", start_cluster=1, clusters=1, parent=2, size=len(xex)),
        entry("ArcadeInfo.xml", start_cluster=2, clusters=1, parent=2, size=len(arcade))
        if with_arcade else
        entry("readme.txt", start_cluster=2, clusters=1, parent=2, size=len(extra)),
        entry("Thumbs.db", start_cluster=3, clusters=1, parent=2, size=len(thumbs)),
        entry("emptydir", is_dir=True, parent=2),
        entry("media", is_dir=True, parent=2),
        entry("title.png", start_cluster=4, clusters=1, parent=7, size=len(png)),
        entry("big.bin", start_cluster=5, clusters=3, parent=7, size=len(big)),
    ]
    payloads = [(1, xex), (2, arcade if with_arcade else extra), (3, thumbs), (4, png), (5, big)]

    table = b"".join(entries) + bytes(64)

    header = bytearray(TABLE_START)
    header[0:4] = b"LIVE" if live else b"CON "
    header[0x300:0x300 + 24] = b"Header Fallback Game Nam"

    body = bytearray(table.ljust(CLUSTER, b"\x00"))
    for cluster, data in payloads:
        body += data.ljust(CLUSTER, b"\x00")

    with open(path, "wb") as f:
        f.write(bytes(header))
        if live:
            # path indicator != 0xFFFF -> data start 0xD000 with 0x2000 hash blocks
            gap = bytearray(CLUSTER)
            struct.pack_into(">H", gap, 0x32, 0x0000)
            f.write(bytes(gap))
        f.write(bytes(body))
        f.write(bytes(0x1000))


def build_iso_tree(root):
    os.makedirs(os.path.join(root, "media", "audio"), exist_ok=True)
    os.makedirs(os.path.join(root, "Content"), exist_ok=True)
    payloads = {
        "default.xex": b"XEX2" + bytes(3000),
        "ArcadeInfo.xml": b"<ArcadeInfo><Name>ISO Test Title</Name></ArcadeInfo>",
        "Thumbs.db": b"junk",
        "media/title.png": b"\x89PNG\r\n\x1a\n" + bytes(2048 * 3 + 17),
        "media/audio/theme.wma": bytes((i * 13) & 0xFF for i in range(9000)),
        "Content/data.bin": bytes(70000),
        "zero.bin": b"",
    }
    for rel, data in payloads.items():
        full = os.path.join(root, rel)
        os.makedirs(os.path.dirname(full), exist_ok=True)
        with open(full, "wb") as f:
            f.write(data)


def main():
    os.makedirs(OUT, exist_ok=True)
    stfs = os.path.join(OUT, "Synthetic Arcade Game")
    build_stfs(stfs)
    print("stfs:", stfs, os.path.getsize(stfs), "bytes")

    stfs2 = os.path.join(OUT, "No Arcade Info Game")
    build_stfs(stfs2, with_arcade=False)
    print("stfs2:", stfs2, os.path.getsize(stfs2), "bytes")

    live = os.path.join(OUT, "Live Package Game")
    build_stfs(live, live=True)
    print("live:", live, os.path.getsize(live), "bytes")

    tree = os.path.join(OUT, "iso_tree")
    build_iso_tree(tree)
    iso = os.path.join(OUT, "Iso Game.iso")
    subprocess.run([sys.executable, os.path.join(REF, "xiso.py"), "create", tree, iso], check=True)
    print("iso:", iso, os.path.getsize(iso), "bytes")


if __name__ == "__main__":
    main()
