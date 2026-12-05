import importlib.util
import json
import tempfile
import unittest
from pathlib import Path

HOOK = Path(__file__).with_name("block_new_comments.py")
spec = importlib.util.spec_from_file_location("block_new_comments", HOOK)
hook = importlib.util.module_from_spec(spec)
spec.loader.exec_module(hook)


def no_head(path):
    return ""


def edit(old, new, path="C:/repo/A.kt"):
    return json.dumps({"tool_name": "Edit", "tool_input": {"file_path": path, "old_string": old, "new_string": new}})


def write(content, path):
    return json.dumps({"tool_name": "Write", "tool_input": {"file_path": path, "content": content}})


class BlockNewCommentsTest(unittest.TestCase):
    def assertBlocked(self, result, *lines):
        code, out, err = result
        self.assertEqual(2, code)
        self.assertEqual("", out)
        self.assertIn("no new comments; a one-line *why* only, CLAUDE.md → Architecture → Comments", err)
        for line in lines:
            self.assertIn(line, err)

    def assertAllowedSilently(self, result):
        self.assertEqual((0, "", ""), result)

    def assertContext(self, result, text):
        code, out, err = result
        self.assertEqual(0, code)
        self.assertEqual("", err)
        output = json.loads(out)["hookSpecificOutput"]
        self.assertEqual("PreToolUse", output["hookEventName"])
        self.assertNotIn("permissionDecision", output)
        self.assertIn(text, output["additionalContext"])

    def test_new_kdoc_is_blocked(self):
        result = hook.run(edit("fun a() = 1", "/** Returns one. */\nfun a() = 1"), no_head)
        self.assertBlocked(result, "/** Returns one. */")

    def test_new_block_comment_is_blocked(self):
        result = hook.run(edit("val a = 1", "/*\n  the answer\n*/\nval a = 1"), no_head)
        self.assertBlocked(result, "the answer")

    def test_two_consecutive_new_line_comments_are_blocked(self):
        result = hook.run(edit("val a = 1", "// first\n// second\nval a = 1"), no_head)
        self.assertBlocked(result, "// first", "// second")

    def test_two_separate_new_line_comments_get_the_reminder(self):
        result = hook.run(edit("val a = 1", "// first\nval a = 1\n// second\nval b = 2"), no_head)
        self.assertContext(result, "New // comment: keep it only if it is a one-line why")

    def test_one_new_line_comment_gets_the_reminder(self):
        result = hook.run(edit("val a = 1", "// why: the API rounds down\nval a = 1"), no_head)
        self.assertContext(
            result, "New // comment: keep it only if it is a one-line why (CLAUDE.md → Architecture → Comments)."
        )

    def test_line_comment_moved_within_the_edit_passes(self):
        old = "    // keep in sync\n    // with the server\nval a = 1\nval b = 2"
        new = "val a = 1\n// keep in sync\n// with the server\nval b = 2"
        self.assertAllowedSilently(hook.run(edit(old, new), no_head))

    def test_comment_present_at_head_passes(self):
        head = "/** Old KDoc. */\nfun a() = 1\n"
        self.assertAllowedSilently(hook.run(edit("fun a() = 1", "    /** Old KDoc. */\nfun a() = 1"), lambda p: head))

    def test_kdoc_reindented_across_lines_passes_when_at_head(self):
        head = "/**\n * Old KDoc.\n */\nfun a() = 1\n"
        new = "    /**\n     * Old KDoc.\n     */\n    fun a() = 1"
        self.assertAllowedSilently(hook.run(edit("fun a() = 1", new), lambda p: head))

    def test_write_of_a_new_file_with_a_comment_is_blocked(self):
        with tempfile.TemporaryDirectory() as folder:
            path = str(Path(folder, "New.kt"))
            self.assertBlocked(hook.run(write("/** New. */\nclass New\n", path), no_head), "/** New. */")

    def test_write_over_an_existing_file_keeping_its_comments_passes(self):
        with tempfile.TemporaryDirectory() as folder:
            file = Path(folder, "Old.kt")
            file.write_text("// first\n// second\nclass Old\n", encoding="utf-8", newline="\n")
            content = "// first\n// second\nclass Old {\n    val a = 1\n}\n"
            self.assertAllowedSilently(hook.run(write(content, str(file)), no_head))

    def test_double_slash_inside_strings_is_not_a_comment(self):
        new = 'val url = "http://x"\nval raw = """a // b"""\nval c = \'/\'\nval a = 1'
        self.assertAllowedSilently(hook.run(edit("val a = 1", new), no_head))

    def test_kts_files_are_checked(self):
        self.assertBlocked(hook.run(edit("x", "/* c */\nx", "C:/repo/build.gradle.kts"), no_head), "/* c */")

    def test_other_files_are_ignored(self):
        self.assertAllowedSilently(hook.run(edit("x", "/** c */\n// a\n// b\nx", "C:/repo/README.md"), no_head))

    def test_malformed_json_warns_and_allows(self):
        self.assertContext(hook.run("{not json", no_head), "comment hook couldn't check: ")

    def test_failing_git_warns_and_allows(self):
        def broken(path):
            raise OSError("git not found")

        self.assertContext(hook.run(edit("x", "/** c */\nx"), broken), "comment hook couldn't check: git not found")

    def test_head_text_of_a_file_outside_any_repo_is_empty(self):
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual("", hook.head_text(str(Path(folder, "Scratch.kt"))))

    def test_head_text_of_a_new_file_in_the_repo_is_empty(self):
        self.assertEqual("", hook.head_text(str(Path(__file__).with_name("NotInHead.kt"))))

    def test_head_text_reads_the_committed_file(self):
        self.assertIn("PreToolUse hook", hook.head_text(str(HOOK.with_name("block_inline_edits.py"))))

    def test_comment_moved_from_another_changed_file_passes(self):
        with tempfile.TemporaryDirectory() as folder:
            def run_git(*args):
                hook.git(Path(folder), "-c", "user.name=t", "-c", "user.email=t@t", "-c", "commit.gpgsign=false", *args).check_returncode()

            run_git("init", "-q")
            source = Path(folder, "Source.kt")
            source.write_text("/** Moved KDoc. */\nfun a() = 1\n// moved why\n// second line\nval b = 2\n", encoding="utf-8", newline="\n")
            run_git("add", ".")
            run_git("commit", "-q", "-m", "init")
            source.write_text("val b = 2\n", encoding="utf-8", newline="\n")
            target = str(Path(folder, "Target.kt"))
            content = "/** Moved KDoc. */\nfun a() = 1\n// moved why\n// second line\n"
            self.assertAllowedSilently(hook.run(write(content, target)))
            self.assertBlocked(hook.run(write("/** Fresh. */\n" + content, target)), "/** Fresh. */")

    def test_changed_heads_outside_any_repo_is_empty(self):
        with tempfile.TemporaryDirectory() as folder:
            self.assertEqual("", hook.changed_heads(str(Path(folder, "Scratch.kt"))))


if __name__ == "__main__":
    unittest.main()
