import functools
import importlib.util
import json
import subprocess
import sys
from pathlib import Path

RULE = "no new comments; a one-line *why* only, CLAUDE.md → Architecture → Comments"
REMINDER = "New // comment: keep it only if it is a one-line why (CLAUDE.md → Architecture → Comments)."


@functools.cache
def tokenizer():
    path = Path(__file__).resolve().parents[2] / "scripts" / "new-comments.py"
    spec = importlib.util.spec_from_file_location("new_comments", path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def git(folder: Path, *args: str) -> subprocess.CompletedProcess:
    return subprocess.run(
        ["git", "-C", str(folder), "-c", "core.quotepath=off", *args],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )


def head_text(path: str) -> str:
    file = Path(path)
    if not file.parent.is_dir():
        return ""
    listed = git(file.parent, "ls-tree", "--name-only", "HEAD", "--", file.name)
    if listed.returncode != 0:
        if "not a git repository" in listed.stderr:
            return ""
        raise OSError(f"git ls-tree failed: {listed.stderr.strip()}")
    if not listed.stdout.strip():
        return ""
    shown = git(file.parent, "show", f"HEAD:./{file.name}")
    if shown.returncode != 0:
        raise OSError(f"git show failed: {shown.stderr.strip()}")
    return shown.stdout


def changed_heads(path: str) -> str:
    folder = Path(path).parent
    if not folder.is_dir():
        return ""
    root = git(folder, "rev-parse", "--show-toplevel")
    if root.returncode != 0:
        if "not a git repository" in root.stderr:
            return ""
        raise OSError(f"git rev-parse failed: {root.stderr.strip()}")
    top = Path(root.stdout.strip())
    changed = git(top, "diff", "--no-renames", "--name-only", "HEAD")
    if changed.returncode != 0:
        raise OSError(f"git diff failed: {changed.stderr.strip()}")
    texts = []
    for name in changed.stdout.splitlines():
        if name.endswith((".kt", ".kts")):
            shown = git(top, "show", f"HEAD:{name}")
            if shown.returncode == 0:
                texts.append(shown.stdout)
    return "\n".join(texts)


def comments(text: str):
    shared = tokenizer()
    for match in shared.TOKEN.finditer(text):
        body = match["comment"]
        if body is None:
            continue
        first = text.count("\n", 0, match.start()) + 1
        lines = [line.strip() for line in body.split("\n")]
        content = [line for line in lines if line not in shared.MARKERS | {""}] or [" ".join(lines)]
        yield body.startswith("/*"), first, content


def known_lines(text: str) -> set:
    known = set()
    for _, _, content in comments(text):
        known.update(content)
    return known


def offending(new: str, old: str, head: str):
    known = known_lines(old) | known_lines(head)
    blocks, singles = [], []
    for is_block, first, content in comments(new):
        if all(line in known for line in content):
            continue
        if is_block:
            blocks.append((first, content[0]))
        else:
            singles.append((first, content[0]))
    numbers = {number for number, _ in singles}
    paired = [(n, t) for n, t in singles if n - 1 in numbers or n + 1 in numbers]
    return blocks + paired, bool(singles)


def context(text: str) -> str:
    return json.dumps({"hookSpecificOutput": {"hookEventName": "PreToolUse", "additionalContext": text}})


def run(raw: str, read_head=head_text, read_changed=changed_heads):
    try:
        event = json.loads(raw)
        tool_input = event.get("tool_input") or {}
        path = tool_input.get("file_path") or ""
        if not path.endswith((".kt", ".kts")):
            return 0, "", ""
        if event.get("tool_name") == "Write":
            new = tool_input.get("content") or ""
            try:
                old = Path(path).read_text(encoding="utf-8")
            except FileNotFoundError:
                old = ""
        else:
            new = tool_input.get("new_string") or ""
            old = tool_input.get("old_string") or ""
        head = read_head(path)
        bad, any_new = offending(new, old, head)
        if bad:
            bad, any_new = offending(new, old, head + "\n" + read_changed(path))
    except Exception as error:
        return 0, context(f"comment hook couldn't check: {error}"), ""
    if bad:
        lines = "\n".join(f"  new text line {number}: {text[:160]}" for number, text in sorted(bad))
        return 2, "", f"Blocked by .claude/hooks/block_new_comments.py: {RULE}.\n{lines}"
    if any_new:
        return 0, context(REMINDER), ""
    return 0, "", ""


def main() -> None:
    try:
        raw = sys.stdin.buffer.read().decode("utf-8")
        code, out, err = run(raw)
    except Exception as error:
        code, out, err = 0, context(f"comment hook couldn't check: {error}"), ""
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    if out:
        print(out)
    if err:
        print(err, file=sys.stderr)
    sys.exit(code)


if __name__ == "__main__":
    main()
