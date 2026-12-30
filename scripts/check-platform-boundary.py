#!/usr/bin/env python3
from __future__ import annotations

import argparse
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from template_common import CheckError, parse_simple_yaml, resolve_repository_root, run_git


MAVEN_NAMESPACE = {"m": "http://maven.apache.org/POM/4.0.0"}
DYNAMIC_VERSION_PATTERN = re.compile(r"(?:LATEST|RELEASE|SNAPSHOT|[\[\](,)])", re.IGNORECASE)
PROTECTED_PREFIXES = (".nex/platform-lock.yml", "database/platform/")


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Check Nex Platform dependency and protected-file boundaries.")
    parser.add_argument("--root", default=".")
    parser.add_argument("--base-ref", help="Git revision used to check protected-file changes")
    return parser.parse_args()


def allowlist_sections(path: Path) -> dict[str, list[str]]:
    sections: dict[str, list[str]] = {}
    current: str | None = None
    for raw_line in path.read_text(encoding="utf-8").splitlines():
        stripped = raw_line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        if not raw_line.startswith((" ", "\t")) and stripped.endswith(":"):
            current = stripped[:-1]
            sections[current] = []
        elif current and stripped.startswith("- "):
            sections[current].append(stripped[2:].strip().strip('"').strip("'"))
    return sections


def package_pattern_to_regex(pattern: str) -> re.Pattern[str]:
    escaped = re.escape(pattern)
    escaped = escaped.replace(r"\.\.", r"(?:\..+)?")
    escaped = escaped.replace(r"\*", r"[^.]+")
    return re.compile(r"^" + escaped + r"$")


def find_application_modules(root: Path) -> list[Path]:
    backend = root / "backend"
    modules = [path for path in backend.glob("nex-app-*") if path.is_dir()]
    if len(modules) != 1:
        raise CheckError(f"expected exactly one application business module, found {len(modules)}")
    return modules


def check_java_imports(module: Path, allowed_patterns: list[str], forbidden_patterns: list[str]) -> list[str]:
    errors: list[str] = []
    allowed = [package_pattern_to_regex(pattern) for pattern in allowed_patterns]
    forbidden = [package_pattern_to_regex(pattern) for pattern in forbidden_patterns]
    import_pattern = re.compile(r"^\s*import\s+(?:static\s+)?([^;]+);", re.MULTILINE)
    for java_file in module.rglob("*.java"):
        for imported in import_pattern.findall(java_file.read_text(encoding="utf-8")):
            platform_import = imported.startswith("cn.fleet.module.") or imported.startswith("cn.fleet.framework.")
            if any(pattern.fullmatch(imported) for pattern in forbidden):
                errors.append(f"forbidden platform import in {java_file}: {imported}")
            elif platform_import and not any(pattern.fullmatch(imported) for pattern in allowed):
                errors.append(f"platform import is not allowlisted in {java_file}: {imported}")
    return errors


def text(element: ET.Element | None) -> str:
    return element.text.strip() if element is not None and element.text else ""


def check_poms(root: Path, allowed_coordinates: set[str], platform_version: str) -> list[str]:
    errors: list[str] = []
    for pom in (root / "backend").rglob("pom.xml"):
        try:
            tree = ET.parse(pom)
        except ET.ParseError as error:
            errors.append(f"invalid Maven POM {pom.relative_to(root)}: {error}")
            continue
        project = tree.getroot()
        for repository in project.findall(".//m:repositories/m:repository", MAVEN_NAMESPACE):
            url = text(repository.find("m:url", MAVEN_NAMESPACE))
            if url.startswith(("file:", ".", "/", "\\")) or "${project.basedir}" in url:
                errors.append(f"relative or file Maven repository in {pom.relative_to(root)}: {url}")
        for module in project.findall(".//m:modules/m:module", MAVEN_NAMESPACE):
            value = text(module)
            if value.startswith(("..", "/", "\\")) or ":\\" in value:
                errors.append(f"unsafe Maven module path in {pom.relative_to(root)}: {value}")
        for relative_path in project.findall(".//m:relativePath", MAVEN_NAMESPACE):
            value = text(relative_path)
            if value and (value.startswith(("..", "/", "\\")) or ":\\" in value):
                errors.append(f"unsafe Maven relativePath in {pom.relative_to(root)}: {value}")
        for dependency in project.findall(".//m:dependencies/m:dependency", MAVEN_NAMESPACE):
            group_id = text(dependency.find("m:groupId", MAVEN_NAMESPACE))
            artifact_id = text(dependency.find("m:artifactId", MAVEN_NAMESPACE))
            version = text(dependency.find("m:version", MAVEN_NAMESPACE))
            scope = text(dependency.find("m:scope", MAVEN_NAMESPACE))
            system_path = text(dependency.find("m:systemPath", MAVEN_NAMESPACE))
            coordinate = f"{group_id}:{artifact_id}"
            if system_path or scope == "system":
                errors.append(f"system-path dependency in {pom.relative_to(root)}: {coordinate}")
            if group_id == "cn.fleet" and coordinate != "cn.fleet:nex-dependencies" and coordinate not in allowed_coordinates:
                errors.append(f"Nex dependency is not allowlisted in {pom.relative_to(root)}: {coordinate}")
            if group_id == "cn.fleet" and version:
                if DYNAMIC_VERSION_PATTERN.search(version):
                    errors.append(f"dynamic Nex dependency version in {pom.relative_to(root)}: {coordinate}:{version}")
                if version not in (platform_version, "${nex.platform.version}"):
                    errors.append(f"Nex dependency version differs from platform lock in {pom.relative_to(root)}: {coordinate}:{version}")
    return errors


def check_protected_changes(root: Path, base_ref: str | None) -> list[str]:
    if not base_ref:
        return []
    verification = run_git(root, "rev-parse", "--verify", f"{base_ref}^{{commit}}", check=False)
    if verification.returncode != 0:
        return [f"base revision does not exist: {base_ref}"]
    changed = run_git(root, "diff", "--name-only", f"{base_ref}...HEAD").stdout.splitlines()
    changed.extend(run_git(root, "diff", "--name-only").stdout.splitlines())
    changed.extend(run_git(root, "diff", "--name-only", "--cached").stdout.splitlines())
    for line in run_git(root, "status", "--porcelain", "--untracked-files=all").stdout.splitlines():
        if len(line) >= 4:
            changed.append(line[3:].split(" -> ")[-1])
    violations = sorted({path for path in changed if path == PROTECTED_PREFIXES[0] or path.startswith(PROTECTED_PREFIXES[1])})
    return [f"protected platform file changed in an application task: {path}" for path in violations]


def validate(root: Path, base_ref: str | None) -> list[str]:
    allowlist_path = root / ".nex" / "dependency-allowlist.yml"
    lock_path = root / ".nex" / "platform-lock.yml"
    if not allowlist_path.is_file() or not lock_path.is_file():
        return ["missing dependency allowlist or platform lock"]
    sections = allowlist_sections(allowlist_path)
    allowed_coordinates = set(sections.get("mavenCoordinates", []))
    allowed_packages = sections.get("javaPackagePatterns", [])
    forbidden_packages = sections.get("forbiddenPatterns", [])
    if not allowed_coordinates or not allowed_packages or not forbidden_packages:
        return ["dependency allowlist is incomplete"]
    platform_version = parse_simple_yaml(lock_path).get("platformVersion", "")
    if not platform_version:
        return ["platformVersion is missing from platform lock"]
    modules = find_application_modules(root)
    errors = check_java_imports(modules[0], allowed_packages, forbidden_packages)
    errors.extend(check_poms(root, allowed_coordinates, platform_version))
    errors.extend(check_protected_changes(root, base_ref))
    return errors


def main() -> int:
    args = parse_args()
    try:
        root = resolve_repository_root(args.root)
        errors = validate(root, args.base_ref)
    except CheckError as error:
        errors = [str(error)]
    if errors:
        for error in errors:
            print(f"ERROR: {error}", file=sys.stderr)
        return 1
    print("Platform dependency boundary is valid.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
