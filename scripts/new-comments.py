import ast
import io
import re
import subprocess
import sys
import tokenize
from collections import Counter
from pathlib import Path

TOKEN = re.compile(
    r'"""[\s\S]*?"""'
    r'|"(?:[^"\\\n]|\\.)*"'
    r"|'(?:[^'\\\n]|\\.)+'"
    r"|`[^`\n]*`"
    r"|(?P<comment>//[^\n]*|/\*[\s\S]*?\*/)"
)
MARKERS = {"/**", "/*", "*", "*/"}
SHELL_COMMENT = re.compile(r"(?:^|\s)(#.*)$")
KOTLIN = (".kt", ".kts")
SCRIPTS = (".sh", ".py")


def git(root: str, *args: str) -> str:
    done = subprocess.run(["git", "-C", root, "-c", "core.quotepath=off", *args], capture_output=True, text=True, encoding="utf-8", errors="replace")
    if done.returncode != 0:
        sys.exit(f"git {args[0]} failed: {done.stderr.strip()}")
    return done.stdout


def comment_lines(text: str):
    for match in TOKEN.finditer(text):
        if match["comment"] is None:
            continue
        first = text.count("\n", 0, match.start()) + 1
        for number, line in enumerate(match["comment"].split("\n"), first):
            if line.strip() not in MARKERS | {""}:
                yield number, line.strip()


def python_comment_lines(text: str, where: str):
    try:
        tokens = tokenize.generate_tokens(io.StringIO(text).readline)
        comments = [(t.start[0], t.string.strip()) for t in tokens if t.type == tokenize.COMMENT and not (t.start[0] == 1 and t.string.startswith("#!"))]
        tree = ast.parse(text)
    except (SyntaxError, tokenize.TokenError):
        print(f"warning: {where} did not parse; check that file by eye", file=sys.stderr)
        return
    yield from comments
    for node in ast.walk(tree):
        if isinstance(node, (ast.Module, ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)) and node.body:
            first = node.body[0]
            if isinstance(first, ast.Expr) and isinstance(first.value, ast.Constant) and isinstance(first.value.value, str):
                for number, line in enumerate(first.value.value.split("\n"), first.lineno):
                    if line.strip():
                        yield number, line.strip()


def shell_comment_lines(text: str):
    for number, line in enumerate(text.split("\n"), 1):
        if number == 1 and line.startswith("#!"):
            continue
        match = SHELL_COMMENT.search(line)
        if match:
            yield number, match[1].strip()


def lines_of(path: str, text: str, copy: str = "working copy"):
    if path.endswith(".py"):
        return python_comment_lines(text, f"{path} ({copy})")
    if path.endswith(".sh"):
        return shell_comment_lines(text)
    return comment_lines(text)


def main() -> None:
    root = git(".", "rev-parse", "--show-toplevel").strip()
    changed = git(root, "diff", "--no-renames", "--name-only", "HEAD").splitlines()
    added = git(root, "ls-files", "--others", "--exclude-standard").splitlines()
    paths = sorted({p for p in changed + added if p.endswith(KOTLIN + SCRIPTS)})
    if not paths:
        print("no changed Kotlin, shell or Python files")
        return
    in_head = set(git(root, "ls-tree", "-r", "--name-only", "HEAD").splitlines())
    left = Counter(
        text for path in paths if path in in_head for _, text in lines_of(path, git(root, "show", f"HEAD:{path}"), "HEAD copy: all its working-copy comments are listed")
    )
    found = 0
    for path in paths:
        file = Path(root, path)
        if not file.exists():
            continue
        for number, text in lines_of(path, file.read_text(encoding="utf-8")):
            if left[text] > 0:
                left[text] -= 1
                continue
            found += 1
            print(f"{path}:{number}: {text[:160]}")
    print(f"{found} new comment lines in {len(paths)} changed Kotlin, shell or Python files")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
