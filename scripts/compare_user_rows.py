import os
import shutil
import sqlite3
import sys
import tempfile

USAGE = ("usage: python -I compare_user_rows.py <baseline folder> <now folder> <test Sheet name>...\n"
         "       python -I compare_user_rows.py --baseline <folder> <test Sheet name>...\n"
         "       python -I compare_user_rows.py --empty <folder> <test Sheet name>\n"
         "exit 0 = same (or a usable baseline, or empty), 1 = differ (or not empty), 2 = could not read")

CACHE_TABLES = {"PageStaffSpace"}


class Unreadable(Exception):
    pass


def sheet_tables(con):
    names = [r[0] for r in con.execute("select name from sqlite_master where type = 'table' and name not like 'sqlite_%'")]
    return sorted(n for n in names if n not in CACHE_TABLES
                  and any(c[1] == "sheetId" for c in con.execute(f'pragma table_info("{n}")')))


def table_rows(con, table, owner_column, skip):
    info = list(con.execute(f'pragma table_info("{table}")'))
    columns = [c[1] for c in info]
    keys = [c[1] for c in sorted((c for c in info if c[5] > 0), key=lambda c: c[5])] or columns
    at_owner, at_keys = columns.index(owner_column), [columns.index(k) for k in keys]
    out = {}
    for row in con.execute(f'select * from "{table}"'):
        if row[at_owner] in skip:
            continue
        key = ",".join(f"{k}={row[i]}" for k, i in zip(keys, at_keys))
        out[(table, key)] = (row[at_owner], dict(zip(columns, row)))
    return out


def query(folder, work):
    if not os.path.isfile(os.path.join(folder, "violinsheet.db")):
        raise Unreadable(f"no violinsheet.db in {folder}")
    copy = tempfile.mkdtemp()
    try:
        for name in os.listdir(folder):
            if name.startswith("violinsheet.db"):
                shutil.copy(os.path.join(folder, name), copy)
        con = sqlite3.connect(os.path.join(copy, "violinsheet.db"))
        try:
            return work(con)
        finally:
            con.close()
    except (sqlite3.Error, OSError) as e:
        raise Unreadable(f"{folder}: {e}")
    finally:
        shutil.rmtree(copy, ignore_errors=True)


def read(folder, tests):
    def work(con):
        sheets = dict(con.execute("select id, name from Sheet").fetchall())
        test_ids = {i for i, n in sheets.items() if n in tests}
        rows = table_rows(con, "Sheet", "id", test_ids)
        for table in sheet_tables(con):
            rows.update(table_rows(con, table, "sheetId", test_ids))
        return sheets, rows

    sheets, rows = query(folder, work)
    doubled = sorted(n for n in tests if list(sheets.values()).count(n) > 1)
    return sheets, rows, doubled


def short(value):
    text = repr(value)
    return text if not isinstance(value, bytes) and len(text) <= 40 else None


def describe(old, new):
    parts = []
    for column, before in old.items():
        after = new.get(column)
        if before != after:
            a, b = short(before), short(after)
            parts.append(f"{column}: {a} -> {b}" if a and b else column)
    for column in new.keys() - old.keys():
        parts.append(f"{column} added")
    return "; ".join(parts)


def report_doubled(doubled, sheets):
    for name in doubled:
        print(f"FAIL: {list(sheets.values()).count(name)} Sheets named '{name}' (a test Sheet name)")
    return bool(doubled)


def check_baseline(folder, tests):
    sheets, rows, doubled = read(folder, tests)
    bad = report_doubled(doubled, sheets)
    users = [n for n in sheets.values() if n not in tests]
    if not users:
        print("FAIL: no user Sheets to guard")
        bad = True
    if bad:
        return 1
    print(f"guarding {len(users)} user Sheets, {len(rows)} rows")
    return 0


def compare(old_folder, new_folder, tests):
    sheets_old, old, doubled_old = read(old_folder, tests)
    sheets_new, new, doubled_new = read(new_folder, tests)
    bad = report_doubled(doubled_old, sheets_old) | report_doubled(doubled_new, sheets_new)
    names = {**sheets_old, **sheets_new}

    def label(key, owner):
        return f"{key[0]} {key[1]} on '{names.get(owner, owner)}'"

    gone = [label(k, old[k][0]) for k in sorted(old.keys() - new.keys())]
    added = [label(k, new[k][0]) for k in sorted(new.keys() - old.keys())]
    changed = [f"{label(k, old[k][0])}: {describe(old[k][1], new[k][1])}"
               for k in sorted(old.keys() & new.keys()) if old[k] != new[k]]
    print(f"user rows: {len(old)} before, {len(new)} now; gone {len(gone)}, added {len(added)}, changed {len(changed)}")
    for word, lines in (("gone", gone), ("added", added), ("changed", changed)):
        for line in lines:
            print(word, line)
    return 1 if bad or gone or added or changed else 0


def check_empty(folder, name):
    def work(con):
        ids = [r[0] for r in con.execute("select id from Sheet where name = ?", (name,))]
        if len(ids) != 1:
            return ids, {}
        return ids, {t: con.execute(f'select count(*) from "{t}" where sheetId = ?', (ids[0],)).fetchone()[0]
                     for t in sheet_tables(con)}

    ids, counts = query(folder, work)
    if len(ids) != 1:
        print(f"FAIL: {len(ids)} Sheets named '{name}'")
        return 1
    full = {t: n for t, n in counts.items() if n}
    if full:
        print(f"FAIL: '{name}' is not empty: " + ", ".join(f"{t} {n}" for t, n in sorted(full.items())))
        return 1
    print(f"'{name}' is empty ({len(counts)} tables)")
    return 0


def main(args):
    try:
        if len(args) == 3 and args[0] == "--empty":
            return check_empty(args[1], args[2])
        if len(args) >= 3 and args[0] == "--baseline":
            return check_baseline(args[1], set(args[2:]))
        if len(args) >= 3 and not args[0].startswith("--"):
            return compare(args[0], args[1], set(args[2:]))
    except Unreadable as e:
        print(f"FAIL: could not read the database: {e}")
        return 2
    print(USAGE, file=sys.stderr)
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
