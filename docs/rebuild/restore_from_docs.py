#!/usr/bin/env python3
"""Restore project files encoded in docs/rebuild/source/*.md."""

from __future__ import annotations

import base64
import re
import sys
from pathlib import Path


MARKER = re.compile(r"^<!-- (FILE|BASE64): (.+) -->$")
FENCE = re.compile(r"^(?P<fence>`{3,}|~{3,})(?:[^`~].*)?$")


def entries(source_file: Path):
    lines = source_file.read_text(encoding="utf-8").splitlines()
    i = 0
    while i < len(lines):
        match = MARKER.match(lines[i])
        if not match:
            i += 1
            continue
        kind, relative_path = match.groups()
        i += 1
        while i < len(lines):
            opening = FENCE.match(lines[i])
            if opening:
                break
            i += 1
        if i == len(lines):
            raise ValueError(f"No fenced payload for {relative_path} in {source_file}")
        fence = opening.group("fence")
        i += 1
        payload = []
        while i < len(lines) and not (lines[i].startswith(fence) and lines[i][len(fence):].strip() == ""):
            payload.append(lines[i])
            i += 1
        if i == len(lines):
            raise ValueError(f"Unclosed payload for {relative_path} in {source_file}")
        i += 1
        yield kind, relative_path, "\n".join(payload) + "\n"


def restore(destination: Path) -> int:
    source_root = Path(__file__).parent / "source"
    destination = destination.resolve()
    count = 0
    for source_file in sorted(source_root.glob("*.md")):
        for kind, relative, payload in entries(source_file):
            target = (destination / relative).resolve()
            if not target.is_relative_to(destination):
                raise ValueError(f"Refusing path outside destination: {relative}")
            target.parent.mkdir(parents=True, exist_ok=True)
            if kind == "BASE64":
                target.write_bytes(base64.b64decode("".join(payload.split()), validate=True))
            else:
                target.write_text(payload, encoding="utf-8", newline="\n")
            count += 1
    return count


if __name__ == "__main__":
    target = Path(sys.argv[1]) if len(sys.argv) > 1 else Path.cwd()
    print(f"Restored {restore(target)} files into {target.resolve()}")
