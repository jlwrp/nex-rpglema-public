from __future__ import annotations

import hashlib
import re
import subprocess
from pathlib import Path


APP_CODE_PATTERN = re.compile(r"^[a-z][a-z0-9]*$")
DISPLAY_NAME_PATTERN = re.compile(r"^[A-Za-z0-9\u3400-\u9fff][A-Za-z0-9\u3400-\u9fff ()（）-]*$")
PLACEHOLDER_PATTERN = re.compile(r"__[A-Z][A-Z0-9_]*__")


class CheckError(RuntimeError):
    pass


def placeholder(name: str) -> str:
    return "__" + name + "__"


def run_git(root: Path, *args: str, check: bool = True) -> subprocess.CompletedProcess[str]:
    process = subprocess.run(
        ["git", "-C", str(root), *args],
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
    )
    if check and process.returncode != 0:
        detail = process.stderr.strip() or process.stdout.strip()
        raise CheckError(f"git {' '.join(args)} failed: {detail}")
    return process


def resolve_repository_root(value: str | Path) -> Path:
    requested = Path(value)
    if not requested.exists() or not requested.is_dir():
        raise CheckError(f"repository root is not a directory: {requested}")
    if requested.is_symlink():
        raise CheckError("repository root must not be a symbolic link")
    resolved = requested.resolve()
    anchor = Path(resolved.anchor)
    if resolved == anchor or resolved == Path.home().resolve():
        raise CheckError(f"unsafe repository root: {resolved}")
    top_level = run_git(resolved, "rev-parse", "--show-toplevel").stdout.strip()
    if not top_level or Path(top_level).resolve() != resolved:
        raise CheckError("repository root must be the Git worktree top level")
    return resolved


def tracked_paths(root: Path) -> list[Path]:
    output = run_git(root, "ls-files", "-z").stdout
    return [root / item for item in output.split("\0") if item]


def ensure_clean_worktree(root: Path) -> None:
    if run_git(root, "status", "--porcelain", "--untracked-files=all").stdout.strip():
        raise CheckError("initialization requires a clean Git worktree")


def parse_simple_yaml(path: Path) -> dict[str, str]:
    values: dict[str, str] = {}
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#") or ":" not in line:
            continue
        key, value = line.split(":", 1)
        value = value.strip().strip('"').strip("'")
        if key.strip() and value:
            values[key.strip()] = value
    return values


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def verify_database_manifest(root: Path, manifest_relative: str) -> list[str]:
    errors: list[str] = []
    manifest = root / manifest_relative
    if not manifest.is_file():
        return [f"database checksum manifest is missing: {manifest_relative}"]
    for line_number, raw_line in enumerate(manifest.read_text(encoding="ascii").splitlines(), 1):
        if not raw_line.strip():
            continue
        parts = raw_line.split("  ", 1)
        if len(parts) != 2 or not re.fullmatch(r"[0-9a-f]{64}", parts[0]):
            errors.append(f"invalid checksum line {line_number}: {raw_line}")
            continue
        asset = manifest.parent / parts[1]
        if not asset.is_file():
            errors.append(f"platform database asset is missing: {asset.relative_to(root)}")
        elif sha256(asset) != parts[0]:
            errors.append(f"platform database checksum mismatch: {asset.relative_to(root)}")
    return errors
