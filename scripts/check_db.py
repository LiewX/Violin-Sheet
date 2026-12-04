"""Readable views of the app's database, for tablet checks. Called by `check_db` and `ids_same` in device.sh.

    check_db.py <db> counts           strokes, Symbols, Covers and Text boxes per Sheet
    check_db.py <db> strokes <sheet>  one summary line per stroke (points decoded)
    check_db.py <db> symbols <sheet>  one line per Symbol (id, page, kind, centre, scale, colour), by id
    check_db.py <db> covers <sheet>   one line per Cover (id, page, left, top, right, bottom, colour), by id
    check_db.py <db> texts <sheet>    one line per Text box (id, page, x, y, width, size, italic, colour, link, text), by id,
                                      then "<n> text boxes"
    check_db.py <db> ids <sheet>      stroke ids, one per line, sorted
"""
import sqlite3
import struct
import sys

POINT = struct.Struct("<fffi")  # x, y, pressure, elapsed ms; after a version byte (InkPointCodec.kt)


def points(blob):
    return [POINT.unpack_from(blob, 1 + i * POINT.size)[:2] for i in range((len(blob) - 1) // POINT.size)]


def summary(row):
    sid, page, tool, size, blob = row
    p = points(blob)
    xs, ys = [x for x, _ in p], [y for _, y in p]
    f = lambda x, y: f"({x:.2f},{y:.2f})"
    return (f"id={sid} page={page} tool={tool} size={size:.3f} n={len(p)} first={f(*p[0])} last={f(*p[-1])} "
            f"centroid={f(sum(xs) / len(p), sum(ys) / len(p))} box=[{min(xs):.2f},{min(ys):.2f},{max(xs):.2f},{max(ys):.2f}]"
            if p else f"id={sid} page={page} tool={tool} size={size:.3f} n=0")


def count_of(con, table):
    exists = con.execute("SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?", (table,)).fetchone()
    return f"(SELECT COUNT(*) FROM {table} y WHERE y.sheetId = s.id)" if exists else "NULL"


def main(path, mode, sheet=None):
    if mode in ("strokes", "symbols", "covers", "texts", "ids") and sheet is None:
        sys.exit(__doc__)
    con = sqlite3.connect(path)
    if mode == "counts":
        # An older database has no Symbol (before 7), Cover (before 9) or TextBox (before 10) table: those counts are left out.
        count_symbols = count_of(con, "Symbol")
        count_covers = count_of(con, "Cover")
        count_texts = count_of(con, "TextBox")
        for sid, n, m, c, t in con.execute(
                f"SELECT s.id, (SELECT COUNT(*) FROM InkStroke k WHERE k.sheetId = s.id), {count_symbols}, {count_covers}, "
                f"{count_texts} FROM Sheet s ORDER BY s.id"):
            print(f"Sheet {sid}: {n} strokes" + ("" if m is None else f", {m} symbols") + ("" if c is None else f", {c} covers")
                  + ("" if t is None else f", {t} text boxes"))
    elif mode == "texts":
        rows = con.execute(
            "SELECT id, pageIndex, x, y, width, size, italic, colour, link, text FROM TextBox WHERE sheetId = ? ORDER BY id",
            (int(sheet),)).fetchall()
        for sid, page, x, y, width, size, italic, colour, link, text in rows:
            w = "auto" if width is None else f"{width:.2f}"
            print(f"id={sid} page={page} x={x:.2f} y={y:.2f} width={w} size={size:.3f} italic={bool(italic)} "
                  f"colour=#{colour & 0xFFFFFFFF:08X} link={link} text={text!r}")
        print(f"{len(rows)} text boxes")
    elif mode == "symbols":
        for sid, page, kind, x, y, scale, colour in con.execute(
                "SELECT id, pageIndex, kind, x, y, scale, colour FROM Symbol WHERE sheetId = ? ORDER BY id", (int(sheet),)):
            print(f"id={sid} page={page} kind={kind} x={x:.2f} y={y:.2f} scale={scale:.3f} colour=#{colour & 0xFFFFFFFF:08X}")
    elif mode == "covers":
        for sid, page, l, t, r, b, colour in con.execute(
                'SELECT id, pageIndex, "left", "top", "right", "bottom", colour FROM Cover WHERE sheetId = ? ORDER BY id', (int(sheet),)):
            print(f"id={sid} page={page} l={l:.2f} t={t:.2f} r={r:.2f} b={b:.2f} colour=#{colour & 0xFFFFFFFF:08X}")
    elif mode == "strokes":
        for row in con.execute("SELECT id, pageIndex, tool, size, points FROM InkStroke WHERE sheetId = ? ORDER BY id", (int(sheet),)):
            print(summary(row))
    elif mode == "ids":
        for (sid,) in con.execute("SELECT id FROM InkStroke WHERE sheetId = ? ORDER BY id", (int(sheet),)):
            print(sid)
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    assert points(b"\x01" + POINT.pack(1.5, 2.5, 0.5, 7)) == [(1.5, 2.5)]  # self-check of the point layout
    main(*sys.argv[1:])
