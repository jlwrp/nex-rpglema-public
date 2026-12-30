#!/usr/bin/env python3
from __future__ import annotations

import argparse
import re
import sys
from pathlib import Path

from template_common import CheckError, parse_simple_yaml, resolve_repository_root, verify_database_manifest


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Validate and list ordered Nex database initialization assets.")
    parser.add_argument("--root", default=".")
    parser.add_argument("--format", choices=("text", "paths"), default="text")
    return parser.parse_args()


def ordered_assets(root: Path) -> tuple[str, list[Path]]:
    lock = parse_simple_yaml(root / ".nex" / "platform-lock.yml")
    manifest_relative = lock.get("databaseManifest", "")
    errors = verify_database_manifest(root, manifest_relative)
    if errors:
        raise CheckError("; ".join(errors))

    manifest = root / manifest_relative
    platform_dir = manifest.parent
    descriptor = platform_dir / "MANIFEST.yml"
    files: list[Path] = []
    for line in descriptor.read_text(encoding="utf-8").splitlines():
        match = re.match(r"\s*- file:\s*(\S+)\s*$", line)
        if match:
            asset = platform_dir / match.group(1)
            if not asset.is_file() or asset.suffix.lower() != ".sql":
                raise CheckError(f"invalid platform database asset: {asset.relative_to(root)}")
            files.append(asset)
    if not files:
        raise CheckError("platform database manifest contains no SQL assets")

    app_dir = root / "database" / "app" / "migrations"
    app_files = sorted(path for path in app_dir.glob("*.sql") if path.is_file())
    names = [path.name for path in app_files]
    if len(names) != len(set(names)):
        raise CheckError("duplicate application migration filename")
    files.extend(app_files)

    application = parse_simple_yaml(root / ".nex" / "application.yml")
    database_name = application.get("databaseName", "")
    if database_name == "nex_rpglema" and application.get("initialized") == "false":
        pass
    elif not re.fullmatch(r"[a-z][a-z0-9_]*", database_name):
        raise CheckError(f"unsafe database name: {database_name}")
    return database_name, files


def main() -> int:
    args = parse_args()
    try:
        root = resolve_repository_root(args.root)
        database_name, files = ordered_assets(root)
    except (CheckError, OSError) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    if args.format == "paths":
        for path in files:
            print(path.relative_to(root).as_posix())
    else:
        print(f"Database {database_name}: {len(files)} ordered SQL asset(s) verified.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
