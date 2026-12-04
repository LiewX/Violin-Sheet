import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main():
    root = Path(__file__).resolve().parent.parent
    if len(sys.argv) > 1:
        results = [root / m / "build" / "test-results" for m in sys.argv[1:]]
    else:
        results = sorted(root.glob("**/build/test-results"))
    total = [0, 0, 0, 0]
    for res in results:
        if not res.is_dir():
            print(f"{res}: no test results", file=sys.stderr)
            continue
        module = res.parent.parent
        module = (module.relative_to(root) if module.is_relative_to(root) else module).as_posix()
        for task in sorted(p for p in res.iterdir() if p.is_dir()):
            counts = [0, 0, 0, 0]
            for f in task.glob("**/TEST-*.xml"):
                s = ET.parse(f).getroot()
                for i, k in enumerate(("tests", "failures", "errors", "skipped")):
                    counts[i] += int(s.get(k, 0))
            print(f"{module} {task.name}: {' '.join(map(str, counts))}")
            total = [a + b for a, b in zip(total, counts)]
    print(f"total: {' '.join(map(str, total))}")


if __name__ == "__main__":
    main()
