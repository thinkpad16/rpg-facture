"""Compact, read-only project diagnostics with short fixed output. Run from the repo root (Python 3.12).

  java NAME [METHOD]          method ranges / one method body (tree-sitter)
  tests                       saved JUnit results, no Gradle run
  log [prism|dev|PATH] [--grep RE] [--mod]   deduped errors + markers (.log or .log.gz)
  crash [prism|dev|PATH]      newest crash report: description, exception chain, mod frames
  jar NAME|PATH [CLASS_RE] [-m]   third-party jar: mod id, packages; classes; -m = javap -public
  recipes                     recipe counts per folder + validate_mod.py

Every subcommand only reads files (jar runs javap). Keep it that way: it may be allowlisted.
"""
import argparse
from collections import Counter
import gzip
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PRISM = Path(os.environ.get("APPDATA", "")) / "PrismLauncher/instances/FallenEdenTest/minecraft"
PACK_MODS = Path(os.environ.get("LOCALAPPDATA", "")) / "ua.com.minestar.launcher/packs/falleneden/mods"
JDK = Path(os.environ.get("JAVA_HOME") or Path.home() / ".gradle/jdks/eclipse_adoptium-21-amd64-windows.2")
sys.stdout.reconfigure(encoding="utf-8", errors="replace")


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
    newest = max(p.stat().st_mtime for p in files)
    import datetime
    print("Saved JUnit reports:", len(files), dict(totals), "| written", datetime.datetime.fromtimestamp(newest).strftime("%m-%d %H:%M"))
    return int(bool(totals["failures"] or totals["errors"]))


def resolve_log(where):
    """prism/dev alias -> newest non-empty log (latest.log, else newest .log.gz)."""
    if where not in ("prism", "dev"):
        return Path(where)
    base = (PRISM if where == "prism" else ROOT / "run") / "logs"
    latest = base / "latest.log"
    if latest.exists() and latest.stat().st_size > 0:
        return latest
    older = sorted(base.glob("*.log.gz"), key=lambda p: p.stat().st_mtime, reverse=True)
    if older:
        print(f"(latest.log empty or missing; using {older[0].name})")
        return older[0]
    sys.exit(f"No logs in {base}")


def open_text(path):
    if path.suffix == ".gz":
        return gzip.open(path, "rt", encoding="utf-8", errors="replace")
    return path.open(encoding="utf-8", errors="replace")


def log(path, grep=None, mod=False):
    events = Counter()
    markers = {}
    important = []
    extra = Counter()
    extra_first = {}
    pattern = re.compile(grep) if grep else re.compile(r"mod_template", re.I) if mod else None
    with open_text(path) as stream:
        for number, line in enumerate(stream, 1):
            marker = re.search(r"BUILD (?:SUCCESSFUL|FAILED)|EMI guide check|Reloaded EMI|Jewelcraft:|Forging:|Mining:|Loading Minecraft \S+ with Fabric Loader \S+|Stopping!", line)
            if marker:
                markers[marker[0].split(" with")[0]] = line.strip()[:180]
            msg = re.sub(r"^\[[\d:.]+\] ", "", line.strip())
            if pattern and pattern.search(line):
                key = re.sub(r"\d+", "#", msg)[:200]
                extra[key] += 1
                extra_first.setdefault(key, (number, msg))
            if re.search(r"/ERROR\]|\bFAIL(?:ED|URE)?\b|error:|Caused by:|Exception in thread|Missing texture.*mod_template|Mixin apply.*failed", line):
                events[msg] += 1
                if events[msg] == 1 and ("mod_template" in msg or "FAIL" in msg or "error:" in msg or "Mixin" in msg):
                    important.append((number, msg))
    print(*markers.values(), sep="\n")
    print(path, "diagnostic lines:", events.total(), "distinct:", len(events))
    for number, message in important[:10]:
        print(f"L{number}", message[:220])
    if len(important) > 10:
        print(len(important) - 10, "more matches in full log")
    for message, count in events.most_common(5):
        print(f"{count}x", message[:150])
    if pattern:
        print(f"-- lines matching /{pattern.pattern}/: {extra.total()} total, {len(extra)} distinct")
        for key, count in sorted(extra.items(), key=lambda kv: extra_first[kv[0]][0])[:25]:
            number, msg = extra_first[key]
            print(f"L{number} {count}x {msg[:200]}")
        if len(extra) > 25:
            print(len(extra) - 25, "more distinct lines")


def crash(where):
    if where in ("prism", "dev"):
        base = (PRISM if where == "prism" else ROOT / "run") / "crash-reports"
        reports = sorted(base.glob("crash-*.txt"), key=lambda p: p.stat().st_mtime, reverse=True)
        if not reports:
            sys.exit(f"No crash reports in {base}")
        path = reports[0]
        print(f"{path.name} (newest of {len(reports)})")
    else:
        path = Path(where)
        print(path.name)
    lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    exc_shown = 0
    frames = []
    caused = []
    details = False
    for i, line in enumerate(lines):
        s = line.strip()
        if details:
            if s.startswith("Suspected Mod"):
                print(s[:220])
            continue
        if s.startswith(("Time:", "Description:")):
            print(s[:200])
        elif s.startswith("Caused by:"):
            caused.append(s[:220])
        elif s.startswith("at ") and re.search(r"mod_template|com\.example", s):
            if s not in frames:
                frames.append(s[:200])
        elif re.match(r"(Suspected Mods?|Mixin|Mod File|Failure message):", s) or "Mixin apply" in s:
            print(s[:220])
        elif not exc_shown and re.match(r"^[\w.$]+(Exception|Error)\b", s):
            print(s[:240])
            for nxt in lines[i + 1:i + 4]:
                if nxt.strip().startswith("at "):
                    print("   ", nxt.strip()[:180])
            exc_shown = 1
        if s.startswith("-- System Details --"):
            details = True
    for c in caused[:4]:
        print(c)
    if frames:
        print(f"mod frames ({len(frames)}):")
        for f in frames[:6]:
            print("   ", f)


def find_jar(name):
    path = Path(name)
    if path.suffix == ".jar" and path.exists():
        return path
    pool = list((ROOT / "libs").rglob("*.jar")) + (list(PACK_MODS.glob("*.jar")) if PACK_MODS.exists() else [])
    q = name.lower()
    hits = sorted((p for p in pool if q in p.name.lower()), key=lambda p: (not p.name.lower().startswith(q), len(p.name)))
    if not hits:
        sys.exit(f"No jar matching '{name}' in libs/ or pack mods")
    others = sorted({p.name for p in hits} - {hits[0].name})
    if others:
        print("Also matching:", ", ".join(others[:5]))
    return hits[0]


def jar(name, cls_re=None, members=False):
    path = find_jar(name)
    with zipfile.ZipFile(path) as zf:
        entries = zf.namelist()
        meta = next((n for n in ("fabric.mod.json", "META-INF/neoforge.mods.toml", "META-INF/mods.toml") if n in entries), None)
        print(path.name, f"({len(entries)} entries)")
        if meta == "fabric.mod.json" and not cls_re:
            info = json.loads(zf.read(meta).decode("utf-8", "replace"), strict=False)
            ep = {k: (v if isinstance(v, list) else [v]) for k, v in (info.get("entrypoints") or {}).items()}
            print("id:", info.get("id"), "version:", info.get("version"), "| entrypoints:",
                  "; ".join(f"{k}={[e if isinstance(e, str) else e.get('value') for e in v]}" for k, v in ep.items())[:400])
            if info.get("mixins"):
                print("mixins:", info["mixins"])
        classes = [n[:-6].replace("/", ".") for n in entries if n.endswith(".class") and "$" not in n and not n.startswith("META-INF")]
    if not cls_re:
        packages = Counter(c.rsplit(".", 1)[0] for c in classes)
        print(f"{len(classes)} top-level classes; packages (top 15):")
        for pkg, count in packages.most_common(15):
            print(f"  {count:4} {pkg}")
        print("Next: jar", name, "'api|Plugin' [-m]")
        return
    rx = re.compile(cls_re, re.I)
    matched = [c for c in classes if rx.search(c)]
    print(f"{len(matched)} classes match /{cls_re}/" + (" (showing 40)" if len(matched) > 40 else ""))
    if not members:
        for c in matched[:40]:
            print(" ", c)
        return
    if len(matched) > 8:
        print("Too many for -m; javap on the first 8. Narrow the regex.")
    javap = JDK / "bin" / ("javap.exe" if os.name == "nt" else "javap")
    if not matched:
        return
    out = subprocess.run([str(javap), "-public", "-cp", str(path), *matched[:8]],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    for line in (out.stdout + out.stderr).splitlines():
        line = re.sub(r"\b(?:java\.lang|java\.util|java\.util\.function)\.", "", line.rstrip())
        if line and not line.startswith("Compiled from"):
            print(line[:220])


def recipes():
    base = ROOT / "src/main/resources/data/mod_template/recipe"
    counts = {d.name: sum(1 for _ in d.rglob("*.json")) for d in sorted(base.iterdir()) if d.is_dir()}
    loose = sum(1 for _ in base.glob("*.json"))
    print("recipes:", ", ".join(f"{k}={v}" for k, v in counts.items()), f"| loose={loose} | total={sum(counts.values()) + loose}")
    out = subprocess.run([sys.executable, "-I", str(ROOT / ".agents/skills/mod-assets-and-emi/scripts/validate_mod.py")],
                         capture_output=True, text=True, encoding="utf-8", errors="replace")
    print((out.stdout + out.stderr).strip()[:1500])
    return out.returncode


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = cli.add_subparsers(dest="action", required=True)
    code = commands.add_parser("java")
    code.add_argument("name")
    code.add_argument("method", nargs="?")
    commands.add_parser("tests")
    logs = commands.add_parser("log")
    logs.add_argument("where", nargs="?", default="dev", help="prism, dev (default) or a log path")
    logs.add_argument("--grep", help="also list distinct lines matching this regex")
    logs.add_argument("--mod", action="store_true", help="also list distinct mod_template lines")
    crashes = commands.add_parser("crash")
    crashes.add_argument("where", nargs="?", default="prism", help="prism (default), dev or a report path")
    jars = commands.add_parser("jar")
    jars.add_argument("name", help="jar path or part of its file name (libs/, pack mods)")
    jars.add_argument("cls", nargs="?", help="class-name regex")
    jars.add_argument("-m", "--members", action="store_true", help="javap -public on matched classes (max 8)")
    commands.add_parser("recipes")
    args = cli.parse_args()
    if args.action == "java":
        java(args.name, args.method)
    elif args.action == "tests":
        sys.exit(tests())
    elif args.action == "log":
        log(resolve_log(args.where), args.grep, args.mod)
    elif args.action == "crash":
        crash(args.where)
    elif args.action == "jar":
        jar(args.name, args.cls, args.members)
    else:
        sys.exit(recipes())
