#!/usr/bin/env python3
"""Write a 512x512 opaque four-quadrant test PNG with a magenta edge ring (no dependencies)."""
import struct, sys, zlib
W = H = 512
rows = []
for y in range(H):
    row = bytearray([0])
    for x in range(W):
        # A magenta ring 5% wide at the very edge: the framing check looks for it in the cut icon, so a cut that crops the picture shows no ring.
        if min(x, y, W - 1 - x, H - 1 - y) < W // 20:
            row += bytes((255, 0, 255)); continue
        row += bytes((220, 40, 40) if (x < W // 2 and y < H // 2) else (40, 160, 60) if x >= W // 2 and y < H // 2 else (50, 70, 220) if x < W // 2 else (240, 200, 30))
    rows.append(bytes(row))
raw = b"".join(rows)
def chunk(t, d):
    c = struct.pack(">I", len(d)) + t + d
    return c + struct.pack(">I", zlib.crc32(t + d) & 0xffffffff)
png = b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", W, H, 8, 2, 0, 0, 0)) + chunk(b"IDAT", zlib.compress(raw)) + chunk(b"IEND", b"")
open(sys.argv[1], "wb").write(png)
