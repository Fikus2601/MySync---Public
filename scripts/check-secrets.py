#!/usr/bin/env python3
"""Basic defensive scan of all tracked blobs in reachable history; no secret values printed."""
import re
import subprocess
import sys
import pathlib

patterns = {
    "private key": re.compile(rb"-----BEGIN (?:[A-Z ]+ )?PRIVATE KEY-----"),
    "GitHub token": re.compile(rb"\b(?:gh[pousr]_[A-Za-z0-9_]{20,}|github_pat_[A-Za-z0-9_]{20,})\b"),
    "AWS key": re.compile(rb"\b(?:AKIA|ASIA)[A-Z0-9]{16}\b"),
    "JWT": re.compile(rb"\beyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\b"),
    "literal credential": re.compile(rb"""(?i)\b(?:password|api[_-]?key|token|secret|garminKey|intervalsKey)\w*\s*=\s*["'][A-Za-z0-9_/-]{16,}["']"""),
    "URL credentials": re.compile(rb"https?://[^/\s:]+:[^/\s@]+@"),
}
bad_suffixes = (".fit", ".csv", ".apk", ".jks", ".keystore", ".p12", ".pfx", ".pem", ".key", ".zip", ".log", ".pass", ".password")
def git(args):
    return subprocess.check_output(["git", *args])
objects = {}
for row in git(["rev-list", "--objects", "--all"]).decode().splitlines():
    blob, sep, path = row.partition(" ")
    if sep and path and git(["cat-file","-t",blob]).strip() == b"blob":
        objects[(blob,path)] = git(["cat-file","blob",blob])
# Also scan the staged snapshot so pre-commit runs cover new files.
for row in git(["ls-files","-s","-z"]).decode().split("\0"):
    if not row:
        continue
    meta, path = row.split("\t", 1)
    mode, blob, stage = meta.split()
    if stage == "0":
        objects[(blob,path)] = git(["cat-file","blob",blob])
issues = []
for (blob,path), data in objects.items():
    if path.lower().endswith(bad_suffixes) or pathlib.PurePosixPath(path).name == ".env":
        issues.append((path,"forbidden artifact type"))
    # Regex source contains its own pattern definitions, not secret values.
    if path != "scripts/check-secrets.py":
        issues.extend((path, label) for label,pat in patterns.items() if pat.search(data))
for path,label in sorted(set(issues)):
    print(f"BLOCKED: {path}: {label}", file=sys.stderr)
if issues:
    sys.exit(1)
print(f"Basic secret/artifact scan passed ({len(objects)} historical/staged blobs).")
