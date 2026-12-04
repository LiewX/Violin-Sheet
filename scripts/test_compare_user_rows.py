import os
import sqlite3
import subprocess
import sys
import tempfile
import unittest

SCRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "compare_user_rows.py")
TESTS = ["Test Etude", "Test Spread", "Test Music", "Test Paper"]


def make_db(folder, sheets=((1, "Scales"), (2, "Test Etude")), strokes=(), symbols=(), extra_sql=()):
    os.makedirs(folder, exist_ok=True)
    con = sqlite3.connect(os.path.join(folder, "violinsheet.db"))
    con.execute("create table Sheet (id integer primary key, name text, deletedAt integer)")
    con.execute("create table InkStroke (id text primary key, sheetId integer, pageIndex integer, points blob)")
    con.execute("create table Symbol (id text primary key, sheetId integer, kind text, x real, y real)")
    con.execute("create table PageStaffSpace (sheetId integer, pageIndex integer, staffSpace real, primary key (sheetId, pageIndex))")
    con.execute("create table SettingValue (key text primary key, value text)")
    con.executemany("insert into Sheet values (?, ?, null)", sheets)
    con.executemany("insert into InkStroke values (?, ?, ?, ?)", strokes)
    con.executemany("insert into Symbol values (?, ?, ?, ?, ?)", symbols)
    for sql in extra_sql:
        con.execute(sql)
    con.commit()
    con.close()


def run(*args):
    out = subprocess.run([sys.executable, "-I", SCRIPT, *args], capture_output=True, text=True)
    return out.returncode, out.stdout + out.stderr


BASE_STROKES = [("s1", 1, 0, b"\x01\x02"), ("s2", 2, 0, b"\x03")]
BASE_SYMBOLS = [("y1", 1, "fermata", 10.0, 20.0), ("y2", 2, "accent", 1.0, 2.0)]


class CompareUserRowsTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.mkdtemp()
        self.old = os.path.join(self.tmp, "old")
        self.new = os.path.join(self.tmp, "new")

    def compare(self):
        return run(self.old, self.new, *TESTS)

    def test_same_rows_pass(self):
        make_db(self.old, strokes=BASE_STROKES, symbols=BASE_SYMBOLS)
        make_db(self.new, strokes=BASE_STROKES, symbols=BASE_SYMBOLS)
        code, out = self.compare()
        self.assertEqual(code, 0, out)

    def test_changed_column_on_a_user_sheet_fails_naming_it(self):
        make_db(self.old, strokes=BASE_STROKES, symbols=BASE_SYMBOLS)
        make_db(self.new, strokes=BASE_STROKES, symbols=[("y1", 1, "fermata", 11.5, 20.0), BASE_SYMBOLS[1]])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed Symbol id=y1", out)
        self.assertIn("x: 10.0 -> 11.5", out)
        self.assertNotIn("y: ", out)

    def test_changed_points_blob_fails(self):
        make_db(self.old, strokes=BASE_STROKES)
        make_db(self.new, strokes=[("s1", 1, 0, b"\x01\x09"), BASE_STROKES[1]])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed InkStroke id=s1", out)
        self.assertIn("points", out)

    def test_added_and_gone_user_rows_fail(self):
        make_db(self.old, strokes=BASE_STROKES)
        make_db(self.new, strokes=[("s3", 1, 0, b"\x01"), BASE_STROKES[1]])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("gone InkStroke id=s1", out)
        self.assertIn("added InkStroke id=s3", out)

    def test_changes_on_a_test_sheet_pass(self):
        make_db(self.old, strokes=BASE_STROKES, symbols=BASE_SYMBOLS)
        make_db(self.new, strokes=[BASE_STROKES[0], ("s9", 2, 1, b"\x07")], symbols=[BASE_SYMBOLS[0]])
        code, out = self.compare()
        self.assertEqual(code, 0, out)

    def test_a_new_table_with_sheet_id_is_guarded(self):
        table = "create table TextBox (id text primary key, sheetId integer, text text)"
        make_db(self.old, extra_sql=[table, "insert into TextBox values ('t1', 1, 'dolce')"])
        make_db(self.new, extra_sql=[table, "insert into TextBox values ('t1', 1, 'forte')"])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed TextBox id=t1", out)

    def test_composite_primary_key_rows_are_keyed_by_all_key_columns(self):
        table = "create table PageNote (sheetId integer, pageIndex integer, note real, primary key (sheetId, pageIndex))"
        make_db(self.old, extra_sql=[table, "insert into PageNote values (1, 0, 8.0), (1, 1, 9.0)"])
        make_db(self.new, extra_sql=[table, "insert into PageNote values (1, 0, 8.0), (1, 1, 9.5)"])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed PageNote sheetId=1,pageIndex=1", out)

    def test_a_column_only_in_the_new_row_is_named_as_added(self):
        make_db(self.old, strokes=BASE_STROKES)
        make_db(self.new, strokes=BASE_STROKES, extra_sql=["alter table InkStroke add column color integer"])
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed InkStroke id=s1 on 'Scales': color added", out)

    def test_a_changed_cache_row_on_a_user_sheet_passes(self):
        make_db(self.old, extra_sql=["insert into PageStaffSpace values (1, 0, 8.0)"])
        make_db(self.new, extra_sql=["insert into PageStaffSpace values (1, 0, 9.5), (1, 1, 7.0)"])
        code, out = self.compare()
        self.assertEqual(code, 0, out)

    def test_empty_passes_for_a_test_sheet_with_only_cache_rows(self):
        make_db(self.old, strokes=[("s1", 1, 0, b"\x01")], extra_sql=["insert into PageStaffSpace values (2, 0, 8.0)"])
        code, out = run("--empty", self.old, "Test Etude")
        self.assertEqual(code, 0, out)

    def test_empty_fails_naming_the_tables_with_rows(self):
        make_db(self.old, strokes=[("s2", 2, 0, b"\x01")], symbols=[("y2", 2, "accent", 1.0, 2.0)])
        code, out = run("--empty", self.old, "Test Etude")
        self.assertEqual(code, 1, out)
        self.assertIn("InkStroke 1", out)
        self.assertIn("Symbol 1", out)

    def test_empty_fails_on_a_missing_or_doubled_sheet(self):
        make_db(self.old, sheets=((1, "Scales"), (2, "Test Etude"), (3, "Test Etude")))
        self.assertEqual(run("--empty", self.old, "Test Etude")[0], 1)
        self.assertEqual(run("--empty", self.old, "Test Music")[0], 1)

    def test_empty_of_an_unreadable_folder_gives_2(self):
        code, out = run("--empty", os.path.join(self.tmp, "missing"), "Test Etude")
        self.assertEqual(code, 2, out)

    def test_a_renamed_or_deleted_user_sheet_fails(self):
        make_db(self.old)
        make_db(self.new, sheets=((1, "Scales renamed"), (2, "Test Etude")))
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("changed Sheet id=1", out)

    def test_settings_are_not_guarded(self):
        make_db(self.old, extra_sql=["insert into SettingValue values ('a', '1')"])
        make_db(self.new, extra_sql=["insert into SettingValue values ('a', '2')"])
        code, out = self.compare()
        self.assertEqual(code, 0, out)

    def test_a_doubled_test_sheet_name_fails(self):
        make_db(self.old)
        make_db(self.new, sheets=((1, "Scales"), (2, "Test Etude"), (3, "Test Etude")))
        code, out = self.compare()
        self.assertEqual(code, 1, out)
        self.assertIn("2 Sheets named 'Test Etude'", out)

    def test_an_unreadable_folder_gives_2(self):
        make_db(self.old)
        code, out = run(self.old, os.path.join(self.tmp, "missing"), *TESTS)
        self.assertEqual(code, 2, out)

    def test_an_empty_database_file_gives_2(self):
        make_db(self.old)
        os.makedirs(self.new)
        open(os.path.join(self.new, "violinsheet.db"), "wb").close()
        code, out = self.compare()
        self.assertEqual(code, 2, out)

    def test_baseline_check_counts_user_sheets(self):
        make_db(self.old, strokes=BASE_STROKES, symbols=BASE_SYMBOLS)
        code, out = run("--baseline", self.old, *TESTS)
        self.assertEqual(code, 0, out)
        self.assertIn("guarding 1 user Sheets", out)

    def test_baseline_check_fails_without_user_sheets(self):
        make_db(self.old, sheets=((2, "Test Etude"),))
        code, out = run("--baseline", self.old, *TESTS)
        self.assertEqual(code, 1, out)
        self.assertIn("no user Sheets", out)

    def test_baseline_check_fails_on_a_doubled_test_sheet_name(self):
        make_db(self.old, sheets=((1, "Scales"), (2, "Test Music"), (3, "Test Music")))
        code, out = run("--baseline", self.old, *TESTS)
        self.assertEqual(code, 1, out)
        self.assertIn("2 Sheets named 'Test Music'", out)

    def test_baseline_check_of_an_unreadable_folder_gives_2(self):
        code, out = run("--baseline", os.path.join(self.tmp, "missing"), *TESTS)
        self.assertEqual(code, 2, out)

    def test_no_test_sheet_names_is_a_usage_error(self):
        make_db(self.old)
        make_db(self.new)
        code, out = run(self.old, self.new)
        self.assertEqual(code, 2, out)


if __name__ == "__main__":
    unittest.main()
