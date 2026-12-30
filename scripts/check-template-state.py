#!/usr/bin/env python3
from __future__ import annotations

import argparse
import os
import re
import sys
from pathlib import Path

from template_common import (
    APP_CODE_PATTERN,
    CheckError,
    parse_simple_yaml,
    placeholder,
    resolve_repository_root,
    tracked_paths,
    verify_database_manifest,
)


REGISTERED_PLACEHOLDERS = {
    placeholder("APP_CODE"),
    placeholder("APP_DISPLAY_NAME"),
    placeholder("DB_NAME"),
}


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Validate a Nex template or generated application state.")
    parser.add_argument("--root", default=".")
    parser.add_argument("--mode", choices=("auto", "template", "generated"), default="auto")
    return parser.parse_args()


def find_placeholders(root: Path) -> dict[str, set[str]]:
    found: dict[str, set[str]] = {}
    paths = {path for path in tracked_paths(root) if path.exists()}
    ignored_directories = {
        ".git", ".tmp", ".m2", "node_modules", "target", "dist", "dist-prod", "__pycache__",
        "${env.NEX_MAVEN_LOCAL_REPOSITORY}",
    }
    for current, directories, filenames in os.walk(root):
        directories[:] = [name for name in directories if name not in ignored_directories]
        current_path = Path(current)
        paths.update(current_path / name for name in directories)
        paths.update(current_path / name for name in filenames)
    for path in sorted(paths):
        relative = path.relative_to(root).as_posix()
        path_tokens = {token for token in REGISTERED_PLACEHOLDERS if token in relative}
        if path_tokens:
            found.setdefault(relative, set()).update(path_tokens)
        if not path.is_file():
            continue
        data = path.read_bytes()
        if b"\0" in data:
            continue
        try:
            text = data.decode("utf-8")
        except UnicodeDecodeError:
            continue
        tokens = {token for token in REGISTERED_PLACEHOLDERS if token in text}
        if tokens:
            found.setdefault(relative, set()).update(tokens)
    return found


def pom_platform_versions(root: Path) -> set[str]:
    versions: set[str] = set()
    for pom in (root / "backend").rglob("pom.xml"):
        text = pom.read_text(encoding="utf-8")
        versions.update(re.findall(r"<nex\.platform\.version>([^<]+)</nex\.platform\.version>", text))
    return versions


def validate(root: Path, requested_mode: str) -> list[str]:
    errors: list[str] = []
    application_path = root / ".nex" / "application.yml"
    lock_path = root / ".nex" / "platform-lock.yml"
    if not application_path.is_file() or not lock_path.is_file():
        return ["missing Nex application manifest or platform lock"]
    application = parse_simple_yaml(application_path)
    lock = parse_simple_yaml(lock_path)
    initialized = application.get("initialized")
    mode = requested_mode if requested_mode != "auto" else ("generated" if initialized == "true" else "template")
    expected_initialized = "true" if mode == "generated" else "false"
    if initialized != expected_initialized:
        errors.append(f"mode {mode} requires initialized: {expected_initialized}")

    platform_version = lock.get("platformVersion")
    if not platform_version:
        errors.append("platformVersion is missing from platform lock")
    if lock.get("templateVersion") != "1.0.0":
        errors.append("templateVersion must be exactly 1.0.0")
    versions = pom_platform_versions(root)
    if versions != ({platform_version} if platform_version else set()):
        errors.append(f"backend platform version mismatch: lock={platform_version}, poms={sorted(versions)}")
    manifest_relative = lock.get("databaseManifest", "")
    errors.extend(verify_database_manifest(root, manifest_relative))

    placeholders = find_placeholders(root)
    all_tokens = set().union(*placeholders.values()) if placeholders else set()
    if mode == "template":
        missing = REGISTERED_PLACEHOLDERS - all_tokens
        if missing:
            errors.append(f"registered template placeholders are missing: {sorted(missing)}")
    elif placeholders:
        detail = ", ".join(f"{path}: {sorted(tokens)}" for path, tokens in sorted(placeholders.items()))
        errors.append(f"generated application contains template placeholders: {detail}")

    if mode == "generated":
        code = application.get("applicationCode", "")
        if not APP_CODE_PATTERN.fullmatch(code):
            errors.append("generated applicationCode is invalid")
        expected = {
            "repositoryName": f"nex-{code}",
            "javaBasePackage": f"cn.fleet.app.{code}",
            "databaseName": f"nex_{code}",
            "permissionPrefix": f"{code}:",
            "tablePrefix": f"{code}_",
        }
        for key, value in expected.items():
            if application.get(key) != value:
                errors.append(f"application manifest mismatch for {key}: expected {value}")
        required_module = root / "backend" / f"nex-app-{code}"
        if not required_module.is_dir():
            errors.append(f"generated business module directory is missing: {required_module.relative_to(root)}")
    return errors


def main() -> int:
    args = parse_args()
    try:
        root = resolve_repository_root(args.root)
        errors = validate(root, args.mode)
    except CheckError as error:
        errors = [str(error)]
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1
    print(f"Template state is valid ({args.mode}).")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
