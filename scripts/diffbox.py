"""diffbox.py before.png after.png x0 y0 x1 y1: size and corners of the pixels that differ inside the rectangle.

Stdlib only (no PIL): reads 8-bit non-interlaced RGB/RGBA PNGs, which is what `adb screencap` gives.
"""
import struct
import sys
import zlib


def read_png(path):
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        sys.exit(f"{path}: not a PNG")
    pos, idat, w, h, ctype = 8, b"", 0, 0, 0
    while pos < len(data):
        n, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if kind == b"IHDR":
            w, h, depth, ctype, _, _, inter = struct.unpack(">IIBBBBB", body)
            if depth != 8 or ctype not in (2, 6) or inter:
                sys.exit(f"{path}: only 8-bit RGB/RGBA, non-interlaced PNGs")
        elif kind == b"IDAT":
            idat += body
        pos += 12 + n
    bpp = 3 if ctype == 2 else 4
    raw = zlib.decompress(idat)
    stride = w * bpp
    rows, prev = [], bytearray(stride)
    for y in range(h):
        f = raw[y * (stride + 1)]
        cur = bytearray(raw[y * (stride + 1) + 1:(y + 1) * (stride + 1)])
        for i in range(stride):
            a = cur[i - bpp] if i >= bpp else 0
            b = prev[i]
            c = prev[i - bpp] if i >= bpp else 0
            if f == 1:
                cur[i] = (cur[i] + a) & 255
            elif f == 2:
                cur[i] = (cur[i] + b) & 255
            elif f == 3:
                cur[i] = (cur[i] + (a + b) // 2) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                cur[i] = (cur[i] + pr) & 255
        rows.append(cur)
        prev = cur
    return w, h, bpp, rows


def main():
    if len(sys.argv) != 7:
        sys.exit("usage: diffbox.py before.png after.png x0 y0 x1 y1")
    x0, y0, x1, y1 = map(int, sys.argv[3:])
    w, h, bpp, a = read_png(sys.argv[1])
    w2, h2, bpp2, b = read_png(sys.argv[2])
    if (w, h) != (w2, h2):
        sys.exit("screenshots differ in size")
    x1, y1 = min(x1, w - 1), min(y1, h - 1)
    xs, ys = [], []
    for y in range(max(y0, 0), y1 + 1):
        ra, rb = a[y], b[y]
        for x in range(max(x0, 0), x1 + 1):
            if ra[x * bpp:x * bpp + 3] != rb[x * bpp2:x * bpp2 + 3]:
                xs.append(x)
                ys.append(y)
    if not xs:
        print("none")
        return
    print(f"{max(xs) - min(xs) + 1} x {max(ys) - min(ys) + 1} at ({min(xs)},{min(ys)})-({max(xs)},{max(ys)})")


if __name__ == "__main__":
    main()
