#!/usr/bin/env python3
"""
Token-efficient workspace helper for fabric-mod-template.
Subcommands:
  outline <file> [pattern] [--consts]   Java class/method signatures with Lstart-Lend ranges
  find <regex> [scope] [--limit N] [-i] Fast compact code search (scope: java|main|client|test|res|all)
  files [pattern] [--limit N]           Compact relative file list under src/
  lang <pattern> [--limit N]            Search uk_ua.json + en_us.json side-by-side
  build [--no-validate] [--tests-only] [--task T]
                                        Run validate_mod.py + gradlew with noise stripped
"""

from __future__ import annotations

import argparse
import json
import os
import re
import subprocess
import sys
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parents[4]
JDK21_DEFAULT = Path(r"C:\Users\pasec\.gradle\jdks\eclipse_adoptium-21-amd64-windows.2")
VALIDATE_SCRIPT = ROOT / ".agents" / "skills" / "mod-assets-and-emi" / "scripts" / "validate_mod.py"
LANG_DIR = ROOT / "src" / "main" / "resources" / "assets" / "mod_template" / "lang"

if hasattr(sys.stdout, "reconfigure"):
    sys.stdout.reconfigure(encoding="utf-8", errors="replace")
if hasattr(sys.stderr, "reconfigure"):
    sys.stderr.reconfigure(encoding="utf-8", errors="replace")


# ---------------------------------------------------------------------------
# Java outline parser (string/comment-aware brace depth + signature extractor)
# ---------------------------------------------------------------------------

CONTROL_KEYWORDS = {
    "if", "for", "while", "switch", "catch", "try", "else", "do",
    "synchronized", "return", "throw", "new", "case", "default", "assert",
}

TYPE_DECL_RE = re.compile(
    r"^\s*(?:(?:public|protected|private|static|final|abstract|sealed|non-sealed|strictfp)\s+)*"
    r"(class|interface|enum|record|@interface)\s+([A-Za-z_]\w*)"
)

METHOD_HEAD_RE = re.compile(
    r"^\s*(?:(?:public|protected|private|static|final|abstract|synchronized|native|strictfp|default)\s+)*"
    r"(?:<[^>{};]+>\s+)?"
    r"(?:[A-Za-z_][\w$.<>\[\],\s?]*\s+)?"
    r"([A-Za-z_]\w*)\s*\("
)

CONST_RE = re.compile(
    r"^\s*(?:(?:public|protected|private)\s+)?static\s+final\s+([A-Za-z_][\w$.<>\[\],\s?]*)\s+([A-Z][A-Z0-9_]*)\s*="
)


def strip_java_noise(lines: list[str]) -> list[str]:
    """Return lines with comments and string/char contents replaced by spaces (preserving line count)."""
    out: list[str] = []
    in_block = False
    for line in lines:
        buf: list[str] = []
        i = 0
        n = len(line)
        in_str: str | None = None
        while i < n:
            ch = line[i]
            nxt = line[i + 1] if i + 1 < n else ""
            if in_block:
                if ch == "*" and nxt == "/":
                    in_block = False
                    buf.append("  ")
                    i += 2
                else:
                    buf.append(" ")
                    i += 1
            elif in_str is not None:
                if ch == "\\" and i + 1 < n:
                    buf.append("  ")
                    i += 2
                elif ch == in_str:
                    in_str = None
                    buf.append(ch)
                    i += 1
                else:
                    buf.append(" ")
                    i += 1
            else:
                if ch == "/" and nxt == "/":
                    buf.append(" " * (n - i))
                    break
                if ch == "/" and nxt == "*":
                    in_block = True
                    buf.append("  ")
                    i += 2
                elif ch in ('"', "'"):
                    in_str = ch
                    buf.append(ch)
                    i += 1
                else:
                    buf.append(ch)
                    i += 1
        out.append("".join(buf))
    return out


def compute_brace_ends(clean_lines: list[str]) -> tuple[list[int], dict[int, int]]:
    """Return (depth_before_line, open_line_to_close_line_map) using 0-based line indices."""
    depth_before: list[int] = []
    stack: list[int] = []
    end_for_line: dict[int, int] = {}
    depth = 0
    for idx, line in enumerate(clean_lines):
        depth_before.append(depth)
        for ch in line:
            if ch == "{":
                stack.append(idx)
                depth += 1
            elif ch == "}":
                depth = max(0, depth - 1)
                if stack:
                    open_idx = stack.pop()
                    if open_idx not in end_for_line:
                        end_for_line[open_idx] = idx
    return depth_before, end_for_line


def resolve_path(raw: str) -> Path:
    p = Path(raw)
    if p.is_absolute() and p.exists():
        return p
    cand = ROOT / raw
    if cand.exists():
        return cand
    # Fallback: match unique filename under src/
    name = p.name
    matches = [f for f in (ROOT / "src").rglob(name) if f.is_file()]
    if len(matches) == 1:
        return matches[0]
    if len(matches) > 1:
        print(f"Ambiguous file '{raw}'. Matches:", file=sys.stderr)
        for m in matches[:10]:
            print(f"  {m.relative_to(ROOT).as_posix()}", file=sys.stderr)
        sys.exit(2)
    print(f"File not found: {raw}", file=sys.stderr)
    sys.exit(2)


def cmd_outline(args: argparse.Namespace) -> int:
    path = resolve_path(args.file)
    raw_lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    clean_lines = strip_java_noise(raw_lines)
    depth_before, end_for_line = compute_brace_ends(clean_lines)

    pat = re.compile(args.pattern, re.IGNORECASE) if args.pattern else None
    rel = path.relative_to(ROOT).as_posix() if path.is_relative_to(ROOT) else str(path)

    # Track type depths (brace depth inside each enclosing type)
    type_stack: list[tuple[int, int]] = []  # (body_depth, end_line)
    entries: list[tuple[int, int, int, str]] = []  # (start_1, end_1, indent, sig)

    i = 0
    n = len(clean_lines)
    while i < n:
        while type_stack and i > type_stack[-1][1]:
            type_stack.pop()

        cl = clean_lines[i]
        stripped = cl.strip()
        if not stripped or stripped.startswith("@") or stripped.startswith("package ") or stripped.startswith("import "):
            i += 1
            continue

        d = depth_before[i]
        in_type_body = (not type_stack and d == 0) or (type_stack and d == type_stack[-1][0])

        if not in_type_body:
            i += 1
            continue

        # Gather multi-line declaration up to '{' or ';' (max 5 lines)
        decl_clean = stripped
        decl_raw = raw_lines[i].strip()
        j = i
        while "{" not in decl_clean and ";" not in decl_clean and j + 1 < n and (j - i) < 5:
            j += 1
            nxt_c = clean_lines[j].strip()
            nxt_r = raw_lines[j].strip()
            if nxt_c:
                decl_clean += " " + nxt_c
            if nxt_r:
                decl_raw += " " + nxt_r

        # 1) Type declaration
        tm = TYPE_DECL_RE.match(decl_clean)
        if tm and "{" in decl_clean:
            open_line = next((k for k in range(i, j + 1) if "{" in clean_lines[k]), j)
            end_line = end_for_line.get(open_line, open_line)
            sig = decl_raw.split("{", 1)[0].strip()
            indent = len(type_stack)
            entries.append((i + 1, end_line + 1, indent, sig))
            if end_line > open_line:
                type_stack.append((d + 1, end_line))
            i = j + 1
            continue

        # 2) Method / constructor declaration inside a type
        if type_stack and "(" in decl_clean:
            mm = METHOD_HEAD_RE.match(decl_clean)
            if mm and mm.group(1) not in CONTROL_KEYWORDS and not decl_clean.startswith("return "):
                # Reject field initializers like `static final Foo X = bar(...)`
                before_paren = decl_clean.split("(", 1)[0]
                if "=" not in before_paren:
                    has_body = "{" in decl_clean
                    has_semi = ";" in decl_clean and (not has_body or decl_clean.index(";") < decl_clean.index("{"))
                    if has_body and not has_semi:
                        open_line = next((k for k in range(i, j + 1) if "{" in clean_lines[k]), j)
                        end_line = end_for_line.get(open_line, open_line)
                        sig = decl_raw.split("{", 1)[0].strip()
                        entries.append((i + 1, end_line + 1, len(type_stack), sig))
                        i = j + 1
                        continue
                    elif has_semi:
                        sig = decl_raw.split(";", 1)[0].strip()
                        entries.append((i + 1, j + 1, len(type_stack), sig + ";"))
                        i = j + 1
                        continue

        # 3) Optional static final constants
        if args.consts and type_stack:
            cm = CONST_RE.match(decl_clean)
            if cm:
                sig = raw_lines[i].strip()
                if len(sig) > 110:
                    sig = sig[:107] + "..."
                entries.append((i + 1, i + 1, len(type_stack), sig))

        i += 1

    print(f"# {rel} ({n} lines)")
    shown = 0
    for s, e, ind, sig in entries:
        if pat and not pat.search(sig):
            continue
        if len(sig) > 120:
            sig = sig[:117] + "..."
        rng = f"L{s}" if s == e else f"L{s}-{e}"
        print(f"{'  ' * ind}{rng}: {sig}")
        shown += 1
    if pat and shown == 0:
        print(f"(no symbols matching /{args.pattern}/)")
    return 0


# ---------------------------------------------------------------------------
# Fast compact search
# ---------------------------------------------------------------------------

SCOPE_DIRS = {
    "main": [ROOT / "src" / "main" / "java"],
    "client": [ROOT / "src" / "client" / "java"],
    "test": [ROOT / "src" / "test" / "java"],
    "java": [ROOT / "src" / "main" / "java", ROOT / "src" / "client" / "java", ROOT / "src" / "test" / "java"],
    "res": [ROOT / "src" / "main" / "resources"],
    "all": [ROOT / "src"],
}

TEXT_EXTS = {".java", ".json", ".mcmeta", ".properties", ".toml", ".md", ".py", ".ps1", ".gradle", ".txt", ".yml", ".yaml"}


def iter_scope_files(scope: str):
    roots = SCOPE_DIRS.get(scope)
    if roots is None:
        cand = ROOT / scope
        roots = [cand] if cand.exists() else []
    for base in roots:
        if base.is_file():
            yield base
            continue
        if not base.exists():
            continue
        for dirpath, dirnames, filenames in os.walk(base):
            dirnames[:] = sorted(d for d in dirnames if d not in {".git", "build", "run", ".gradle", "__pycache__"})
            for fn in sorted(filenames):
                p = Path(dirpath) / fn
                if p.suffix.lower() in TEXT_EXTS:
                    yield p


def cmd_find(args: argparse.Namespace) -> int:
    flags = re.IGNORECASE if (args.ignore_case or args.regex == args.regex.lower()) else 0
    try:
        rx = re.compile(args.regex, flags)
    except re.error as exc:
        print(f"Invalid regex: {exc}", file=sys.stderr)
        return 2

    shown = 0
    total = 0
    files_hit = 0
    for f in iter_scope_files(args.scope):
        try:
            text = f.read_text(encoding="utf-8", errors="replace")
        except OSError:
            continue
        if not rx.search(text):
            continue
        files_hit += 1
        rel = f.relative_to(ROOT).as_posix()
        for ln, line in enumerate(text.splitlines(), 1):
            if rx.search(line):
                total += 1
                if shown < args.limit:
                    snippet = line.strip()
                    if len(snippet) > 120:
                        snippet = snippet[:117] + "..."
                    print(f"{rel}:{ln}: {snippet}")
                    shown += 1

    if total == 0:
        print(f"(0 matches for /{args.regex}/ in {args.scope})")
    elif total > shown:
        print(f"... [{shown}/{total} matches across {files_hit} files; raise --limit or narrow scope]")
    else:
        print(f"[{total} matches across {files_hit} files]")
    return 0


def cmd_files(args: argparse.Namespace) -> int:
    rx = re.compile(args.pattern, re.IGNORECASE) if args.pattern else None
    src_root = ROOT / "src"
    hits: list[str] = []
    for dirpath, dirnames, filenames in os.walk(src_root):
        dirnames[:] = sorted(dirnames)
        for fn in sorted(filenames):
            rel = (Path(dirpath) / fn).relative_to(ROOT).as_posix()
            if rx is None or rx.search(rel):
                hits.append(rel)
    for h in hits[: args.limit]:
        print(h)
    if len(hits) > args.limit:
        print(f"... [{args.limit}/{len(hits)} files]")
    else:
        print(f"[{len(hits)} files]")
    return 0


# ---------------------------------------------------------------------------
# Compact UK/EN lang lookup
# ---------------------------------------------------------------------------

def cmd_lang(args: argparse.Namespace) -> int:
    uk_path = LANG_DIR / "uk_ua.json"
    en_path = LANG_DIR / "en_us.json"
    uk = json.loads(uk_path.read_text(encoding="utf-8"))
    en = json.loads(en_path.read_text(encoding="utf-8"))

    rx = re.compile(args.pattern, re.IGNORECASE)
    keys = sorted(set(uk.keys()) | set(en.keys()))
    matches: list[tuple[str, str, str]] = []
    for k in keys:
        uv = str(uk.get(k, "<MISSING>"))
        ev = str(en.get(k, "<MISSING>"))
        if rx.search(k) or rx.search(uv) or rx.search(ev):
            matches.append((k, uv, ev))

    for k, uv, ev in matches[: args.limit]:
        print(f"{k} | UK: {uv} | EN: {ev}")
    if len(matches) > args.limit:
        print(f"... [{args.limit}/{len(matches)} keys]")
    else:
        print(f"[{len(matches)} keys]")
    return 0


# ---------------------------------------------------------------------------
# Quiet validated Gradle build wrapper
# ---------------------------------------------------------------------------

NOISE_PATTERNS = (
    "warning: Cannot find annotation method",
    "warning: unknown enum constant",
    "class file for com.google.errorprone",
    "class file for javax.annotation",
    "reason: class file for",
    "Note: Some input files use or override a deprecated API",
    "Note: Recompile with -Xlint",
    "warning: [deprecation]",
    "warning: [removal]",
    "warning: [unchecked]",
)


def cmd_build(args: argparse.Namespace) -> int:
    # 1) Asset / lang / recipe validation first (fast fail)
    if not args.no_validate and not args.tests_only and VALIDATE_SCRIPT.exists():
        v = subprocess.run(
            [sys.executable, str(VALIDATE_SCRIPT)],
            cwd=str(ROOT),
            capture_output=True,
            text=True,
            encoding="utf-8",
            errors="replace",
        )
        v_out = (v.stdout + "\n" + v.stderr).strip()
        if v.returncode != 0:
            print("VALIDATE FAILED:")
            print(v_out)
            return v.returncode
        first_line = v_out.splitlines()[0] if v_out else "OK"
        print(f"VALIDATE: {first_line}")

    # 2) Gradle task with JDK 21
    env = os.environ.copy()
    if JDK21_DEFAULT.exists():
        env["JAVA_HOME"] = str(JDK21_DEFAULT)

    task = "test" if args.tests_only else args.task
    cmd = [str(ROOT / "gradlew.bat"), task, "--console=plain"]
    if args.args:
        cmd.extend(args.args)

    t0 = time.monotonic()
    proc = subprocess.run(
        cmd,
        cwd=str(ROOT),
        env=env,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    elapsed = time.monotonic() - t0
    combined = (proc.stdout + "\n" + proc.stderr).splitlines()

    suppressed_warnings = sum(
        1 for ln in combined if any(np in ln for np in NOISE_PATTERNS) or "warning:" in ln
    )

    if proc.returncode == 0:
        tasks_run = [ln for ln in combined if ln.startswith("> Task ") and "UP-TO-DATE" not in ln and "FROM-CACHE" not in ln]
        print(f"GRADLE ({task}): BUILD SUCCESSFUL in {elapsed:.1f}s ({len(tasks_run)} executed tasks, {suppressed_warnings} warnings suppressed)")
        return 0

    # Save full raw log so nothing is ever lost
    log_path = ROOT / "build" / "tmp" / "last_build_failure.log"
    log_path.parent.mkdir(parents=True, exist_ok=True)
    log_path.write_text("\n".join(combined), encoding="utf-8")

    # Emit compact failure diagnostics
    print(f"GRADLE ({task}): FAILED in {elapsed:.1f}s (exit {proc.returncode}, full log: build/tmp/last_build_failure.log)")
    kept: list[str] = []
    skip_next_blank = False
    for idx, ln in enumerate(combined):
        if any(np in ln for np in NOISE_PATTERNS):
            skip_next_blank = True
            continue
        if skip_next_blank and not ln.strip():
            skip_next_blank = False
            continue
        # Keep task headers, errors, pointers, test failures, stack top, FAILURE summary
        is_important = (
            ln.startswith("> Task ") and "FAILED" in ln
            or "error:" in ln
            or "FAILED" in ln
            or "FAILURE:" in ln
            or ln.startswith("* What went wrong:")
            or ln.startswith("> ")
            or "Assertion" in ln
            or "Exception" in ln
            or "Caused by:" in ln
            or "at com.example.mod_template" in ln
            or re.match(r"^\s*\^\s*$", ln)
            or (idx > 0 and ("error:" in combined[idx - 1] or "symbol:" in ln or "location:" in ln))
        )
        if is_important:
            kept.append(ln)

    for ln in kept[:120]:
        print(ln)
    if len(kept) > 120:
        print(f"... [{len(kept) - 120} more lines in build/tmp/last_build_failure.log]")
    return proc.returncode


def main() -> int:
    parser = argparse.ArgumentParser(prog="code_lookup.py", description="Token-smart workspace lookup & build helper")
    sub = parser.add_subparsers(dest="cmd", required=True)

    p_out = sub.add_parser("outline", help="Show Java class/method signatures with Lstart-Lend ranges")
    p_out.add_argument("file", help="Relative/absolute path or unique Java filename")
    p_out.add_argument("pattern", nargs="?", default=None, help="Optional case-insensitive regex filter")
    p_out.add_argument("--consts", action="store_true", help="Include static final UPPER_CASE constants")
    p_out.set_defaults(func=cmd_outline)

    p_find = sub.add_parser("find", help="Fast compact regex search")
    p_find.add_argument("regex", help="Regex pattern (smart-case)")
    p_find.add_argument("scope", nargs="?", default="java", help="java|main|client|test|res|all or subdir")
    p_find.add_argument("--limit", type=int, default=40, help="Max lines shown (default 40)")
    p_find.add_argument("-i", "--ignore-case", action="store_true", help="Force case-insensitive")
    p_find.set_defaults(func=cmd_find)

    p_files = sub.add_parser("files", help="List files under src/ matching optional pattern")
    p_files.add_argument("pattern", nargs="?", default=None, help="Optional regex filter")
    p_files.add_argument("--limit", type=int, default=60, help="Max files shown")
    p_files.set_defaults(func=cmd_files)

    p_lang = sub.add_parser("lang", help="Search uk_ua.json and en_us.json side-by-side")
    p_lang.add_argument("pattern", help="Case-insensitive regex over key/uk/en")
    p_lang.add_argument("--limit", type=int, default=30, help="Max entries shown")
    p_lang.set_defaults(func=cmd_lang)

    p_build = sub.add_parser("build", help="Run validate_mod.py + gradlew with noise filtered")
    p_build.add_argument("--no-validate", action="store_true", help="Skip validate_mod.py")
    p_build.add_argument("--tests-only", action="store_true", help="Run only :test task")
    p_build.add_argument("--task", default="build", help="Gradle task (default: build)")
    p_build.add_argument("args", nargs="*", help="Extra Gradle flags")
    p_build.set_defaults(func=cmd_build)

    parsed = parser.parse_args()
    return parsed.func(parsed)


if __name__ == "__main__":
    raise SystemExit(main())
