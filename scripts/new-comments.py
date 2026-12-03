import re
import subprocess
import sys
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


def main() -> None:
    root = git(".", "rev-parse", "--show-toplevel").strip()
    changed = git(root, "diff", "--no-renames", "--name-only", "HEAD").splitlines()
    added = git(root, "ls-files", "--others", "--exclude-standard").splitlines()
    paths = sorted({p for p in changed + added if p.endswith((".kt", ".kts"))})
    if not paths:
        print("no changed Kotlin files")
        return
    in_head = set(git(root, "ls-tree", "-r", "--name-only", "HEAD").splitlines())
    left = Counter(
        text for path in paths if path in in_head for _, text in comment_lines(git(root, "show", f"HEAD:{path}"))
    )
    found = 0
    for path in paths:
        file = Path(root, path)
        if not file.exists():
            continue
        for number, text in comment_lines(file.read_text(encoding="utf-8")):
            if left[text] > 0:
                left[text] -= 1
                continue
            found += 1
            print(f"{path}:{number}: {text[:160]}")
    print(f"{found} new comment lines in {len(paths)} changed Kotlin files")


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
