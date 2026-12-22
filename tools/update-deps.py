#!/usr/bin/env python3
"""Checks or updates gradle/libs.versions.toml against published versions.

Queries Google Maven, Maven Central and the Gradle Plugin Portal for each
declared dependency / plugin.

Usage:
  tools/update-deps.py --check-only   list every dependency with version+status
  tools/update-deps.py               update every outdated version in the catalog

Options:
  --catalog <file>   Catalog to work on (default: gradle/libs.versions.toml)

Check mode exits 0 when everything is current and 1 when something is outdated.
After updating, rebuild and test: ./gradlew assembleBenchmark testDebugUnitTest
"""
import argparse
import concurrent.futures
import re
import sys
import tomllib
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DEFAULT_CATALOG = ROOT / "gradle" / "libs.versions.toml"

REPOSITORIES = [
    "https://dl.google.com/android/maven2",
    "https://repo1.maven.org/maven2",
]
PLUGIN_PORTAL = "https://plugins.gradle.org/m2"
TIMEOUT_S = 8


def metadata_url(base: str, group: str, artifact: str) -> str:
    return f"{base}/{group.replace('.', '/')}/{artifact}/maven-metadata.xml"


def version_key(version: str):
    """Sortable key: 1.10 > 1.9, pre-releases below their final version."""
    key = []
    for part in re.split(r"[._-]", version):
        if part.isdigit():
            key.append((1, int(part), ""))
        else:
            match = re.match(r"(\d+)(.*)", part)
            if match:
                key.append((1, int(match.group(1)), match.group(2)))
            else:
                key.append((0, 0, part))
    return key


def is_stable(version: str) -> bool:
    return not re.search(r"(?i)(alpha|beta|rc|dev|snapshot|preview|eap|m\d)", version)


def latest_of(versions):
    stable = [v for v in versions if is_stable(v)]
    return max(stable or versions, key=version_key) if versions else None


def fetch_versions(group: str, artifact: str):
    """Latest version across the Maven repositories, or None if unreachable."""
    found = []
    for base in REPOSITORIES:
        try:
            with urllib.request.urlopen(
                metadata_url(base, group, artifact), timeout=TIMEOUT_S
            ) as response:
                root = ET.fromstring(response.read())
            found.extend(v.text for v in root.iter("version") if v.text)
            release = root.findtext("versioning/release")
            if release:
                found.append(release)
        except Exception:
            continue
    return latest_of(found)


def fetch_plugin_version(plugin_id: str):
    marker = f"{plugin_id}.gradle.plugin"
    for base in (PLUGIN_PORTAL, *REPOSITORIES):
        try:
            with urllib.request.urlopen(
                metadata_url(base, plugin_id, marker), timeout=TIMEOUT_S
            ) as response:
                root = ET.fromstring(response.read())
            versions = [v.text for v in root.iter("version") if v.text]
            if versions:
                return latest_of(versions)
        except Exception:
            continue
    return None


def version_source(entry: dict):
    """Where the version lives: ('versions', key), ('inline', None) or None."""
    value = entry.get("version")
    if isinstance(value, dict):
        if isinstance(value.get("ref"), str):
            return ("versions", value["ref"])
        return None
    if isinstance(value, str) and value and "{" not in value:
        return ("inline", None)
    return None


class Entry:
    def __init__(self, label, group, artifact, current, kind, source, alias, section):
        self.label = label
        self.group = group
        self.artifact = artifact
        self.current = current
        self.kind = kind
        self.source = source
        self.alias = alias
        self.section = section


def collect(catalog: dict) -> list[Entry]:
    versions = catalog.get("versions", {})
    entries = []
    for alias, entry in catalog.get("libraries", {}).items():
        if not isinstance(entry, dict):
            continue
        group, name = entry.get("group"), entry.get("name")
        source = version_source(entry)
        if not group or not name or not source:
            continue
        current = (versions.get(source[1]) if source[0] == "versions" else
                   entry.get("version"))
        if not isinstance(current, str) or not current:
            continue
        entries.append(Entry(f"{group}:{name}", group, name, current,
                             "library", source, alias, "libraries"))
    for alias, entry in catalog.get("plugins", {}).items():
        if not isinstance(entry, dict):
            continue
        plugin_id = entry.get("id")
        source = version_source(entry)
        if not plugin_id or not source:
            continue
        current = (versions.get(source[1]) if source[0] == "versions" else
                   entry.get("version"))
        if not isinstance(current, str) or not current:
            continue
        entries.append(Entry(f"plugin {plugin_id}", plugin_id,
                             f"{plugin_id}.gradle.plugin", current,
                             "plugin", source, alias, "plugins"))
    return entries


def resolve_latest(entry: Entry):
    if entry.kind == "plugin":
        return fetch_plugin_version(entry.group)
    return fetch_versions(entry.group, entry.artifact)


def edit_catalog(path: Path, targets: dict) -> list[str]:
    """Applies {('versions', key) or ('inline', alias, section): version}."""
    lines = path.read_text().splitlines(keepends=True)
    section = None
    applied = []
    inline_done = set()
    for index, line in enumerate(lines):
        ending = "\n" if line.endswith("\n") else ""
        body = line[:-1] if ending else line
        header = re.match(r"\s*\[([\w-]+)\]", body)
        if header:
            section = header.group(1)
            continue
        if section == "versions":
            match = re.match(r'(\s*)([\w-]+)(\s*=\s*")([^"]+)(".*)', body)
            if match and ("versions", match.group(2)) in targets:
                new = targets[("versions", match.group(2))]
                lines[index] = (
                    f'{match.group(1)}{match.group(2)}{match.group(3)}{new}'
                    f'{match.group(5)}{ending}'
                )
                applied.append(f"{match.group(2)} {match.group(4)} -> {new}")
            continue
        if section in ("libraries", "plugins"):
            alias_match = re.match(r"\s*([\w-]+)\s*=", body)
            if not alias_match:
                continue
            alias = alias_match.group(1)
            key = ("inline", alias, section)
            if key in targets and ("version", alias, section) not in inline_done:
                match = re.search(r'(version\s*=\s*")([^"]+)(")', body)
                if match:
                    new = targets[key]
                    lines[index] = (
                        body[:match.start()] +
                        f'{match.group(1)}{new}{match.group(3)}' +
                        body[match.end():] + ending
                    )
                    applied.append(f"{alias} {match.group(2)} -> {new}")
                    inline_done.add(("version", alias, section))
    path.write_text("".join(lines))
    return applied


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--check-only", action="store_true",
                        help="list all dependencies with version and status")
    parser.add_argument("--catalog", default=str(DEFAULT_CATALOG),
                        help="catalog file to work on")
    args = parser.parse_args()

    catalog_path = Path(args.catalog)
    catalog = tomllib.loads(catalog_path.read_text())
    entries = collect(catalog)

    print(f"Checking {len(entries)} declared dependencies from {catalog_path}...\n")
    with concurrent.futures.ThreadPoolExecutor(max_workers=12) as pool:
        latest = dict(zip([id(e) for e in entries], pool.map(resolve_latest, entries)))

    def status(entry):
        new = latest[id(entry)]
        if new is None:
            return "unknown", new
        return ("outdated" if version_key(new) > version_key(entry.current)
                else "up to date"), new

    if args.check_only:
        width = max(len(e.label) for e in entries)
        for entry in sorted(entries, key=lambda e: e.label):
            state, new = status(entry)
            latest_text = new or "?"
            print(f"  {entry.label:<{width}}  {entry.current:<14} {latest_text:<14} {state}")
        outdated = sum(1 for e in entries if status(e)[0] == "outdated")
        print(f"\n{outdated} outdated, {len(entries) - outdated} current or unknown.")
        return 1 if outdated else 0

    targets = {}
    for entry in entries:
        new = latest[id(entry)]
        if not new or version_key(new) <= version_key(entry.current):
            continue
        if entry.source[0] == "versions":
            key = ("versions", entry.source[1])
            if key not in targets or version_key(new) > version_key(targets[key]):
                targets[key] = new
        else:
            targets[("inline", entry.alias, entry.section)] = new

    if not targets:
        print("Everything is up to date.")
        return 0

    applied = edit_catalog(catalog_path, targets)
    print(f"Updated {len(applied)} version(s):")
    for change in applied:
        print(f"  {change}")
    print("\nNow rebuild and test: ./gradlew assembleBenchmark testDebugUnitTest")
    print("Some updates need coordination: Media3 with the Jellyfin FFmpeg decoder,")
    print("libmpv with the locally built AAR (app/libs/libmpv-local.aar overrides it),")
    print("and the Kotlin Compose plugin with the Kotlin version AGP expects.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
