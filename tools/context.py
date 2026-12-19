"""Compact project diagnostics. Run from the repository root with Python 3.12."""
import argparse
from collections import Counter
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
sys.stdout.reconfigure(encoding="utf-8")


def java(name, method):
    sys.path.insert(0, str(ROOT / ".gradle/codex-tools"))
    try:
        import tree_sitter_java
        from tree_sitter import Language, Parser
    except ImportError:
        sys.exit("Install: python -m pip install --only-binary=:all: --target .gradle/codex-tools tree-sitter==0.25.2 tree-sitter-java==0.23.5")
    parser = Parser(Language(tree_sitter_java.language()))
    found = False
    for path in (ROOT / "src").rglob(name + ".java"):
        data = path.read_bytes()
        tree = parser.parse(data)
        print(path.relative_to(ROOT).as_posix(), "PARSE ERROR" if tree.root_node.has_error else "")
        todo = [tree.root_node]
        while todo:
            node = todo.pop()
            if node.type in ("method_declaration", "constructor_declaration"):
                key = node.child_by_field_name("name").text.decode()
                if method and key != method:
                    continue
                found = True
                print(f"{node.start_point.row+1}-{node.end_point.row+1}", end=" ")
                if method:
                    print(node.text.decode())
                else:
                    params = node.child_by_field_name("parameters").text.decode()
                    print(key + " ".join(params.split()))
            else:
                todo.extend(reversed(node.named_children))
    if not found:
        sys.exit("No matching Java declarations")


def tests():
    files = sorted((ROOT / "build/test-results/test").glob("TEST-*.xml"))
    if not files:
        sys.exit("No JUnit reports")
    totals = Counter()
    for path in files:
        suite = ET.parse(path).getroot()
        for key in ("tests", "failures", "errors", "skipped"):
            totals[key] += int(suite.get(key, 0))
        for case in suite.iter("testcase"):
            for issue in case:
                if issue.tag in ("failure", "error"):
                    print(path.name, case.get("name"), issue.get("message", "")[:240])
    print("Saved JUnit reports:", len(files), dict(totals))
    return int(bool(totals["failures"] or totals["errors"]))


def log(path):
    events = Counter()
    markers = {}
    important = []
    with path.open(encoding="utf-8", errors="replace") as stream:
        for number, line in enumerate(stream, 1):
            marker = re.search(r"BUILD (?:SUCCESSFUL|FAILED)|EMI guide check|Reloaded EMI|Jewelcraft:|Forging:|Mining:", line)
            if marker:
                markers[marker[0]] = line.strip()[:180]
            if re.search(r"/ERROR\]|\bFAIL(?:ED|URE)?\b|error:|Caused by:|Exception in thread|Missing texture.*mod_template", line):
                msg = re.sub(r"^\[[\d:]+\] ", "", line.strip())
                events[msg] += 1
                if events[msg] == 1 and ("mod_template" in msg or "FAIL" in msg or "error:" in msg):
                    important.append((number, msg))
    print(*markers.values(), sep="\n")
    print(path, "diagnostic lines:", events.total(), "distinct:", len(events))
    for number, message in important[:10]:
        print(f"L{number}", message[:220])
    if len(important) > 10:
        print(len(important) - 10, "more matches in full log")
    for message, count in events.most_common(5):
        print(f"{count}x", message[:150])


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    commands = cli.add_subparsers(dest="action", required=True)
    code = commands.add_parser("java")
    code.add_argument("name")
    code.add_argument("method", nargs="?")
    commands.add_parser("tests")
    logs = commands.add_parser("log")
    logs.add_argument("path", nargs="?", type=Path, default=ROOT / "run/logs/latest.log")
    args = cli.parse_args()
    if args.action == "java":
        java(args.name, args.method)
    elif args.action == "tests":
        sys.exit(tests())
    else:
        log(args.path)
