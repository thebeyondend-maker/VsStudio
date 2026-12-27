#!/usr/bin/env python3
"""Download and bundle the Termux arm64 Clang toolchain for the Android APK.

The build must fail if the toolchain cannot be downloaded: otherwise the APK
would compile successfully but C/C++ execution would fail at runtime.
"""
from __future__ import annotations

import gzip
import hashlib
import lzma
import pathlib
import re
import subprocess
import tarfile
import tempfile
import urllib.error
import urllib.request

REPO = "https://packages.termux.dev/apt/termux-main/"
ARCH = "aarch64"
PACKAGES_INDEX = f"dists/stable/main/binary-{ARCH}/Packages"
OUT = pathlib.Path(__file__).parent / "app/src/main/assets/toolchain.tgz"
ROOT_IN_DEB = pathlib.Path("data/data/com.termux/files/usr")
WANTED = ("clang", "lld")
TIMEOUT = 180


def fetch(url: str) -> bytes:
    request = urllib.request.Request(
        url,
        headers={"User-Agent": "VsStudio-toolchain-builder/1.0"},
    )
    with urllib.request.urlopen(request, timeout=TIMEOUT) as response:
        return response.read()


def package_index() -> str:
    errors = []
    candidates = (
        (PACKAGES_INDEX + ".xz", lzma.decompress),
        (PACKAGES_INDEX + ".gz", gzip.decompress),
        (PACKAGES_INDEX, lambda data: data),
    )
    for path, decompress in candidates:
        try:
            return decompress(fetch(REPO + path)).decode("utf-8")
        except (OSError, UnicodeError, lzma.LZMAError, urllib.error.URLError) as exc:
            errors.append(f"{path}: {exc}")
    raise RuntimeError("Cannot download Termux package index:\n" + "\n".join(errors))


def parse_index(contents: str) -> dict[str, dict[str, str]]:
    packages: dict[str, dict[str, str]] = {}
    for paragraph in re.split(r"\n\s*\n", contents):
        fields: dict[str, str] = {}
        current = None
        for line in paragraph.splitlines():
            if line[:1].isspace() and current:
                fields[current] += "\n" + line.strip()
            elif ": " in line:
                current, value = line.split(": ", 1)
                fields[current] = value
        name = fields.get("Package")
        if name:
            packages[name] = fields
    return packages


def dependency_names(expression: str) -> list[str]:
    """Return package names from Debian dependency groups, preferring first alternatives."""
    result = []
    for group in expression.split(","):
        alternatives = group.strip().split("|")
        for alternative in alternatives:
            match = re.match(r"\s*([a-zA-Z0-9][a-zA-Z0-9+.-]*)", alternative)
            if match:
                result.append(match.group(1))
                break
    return result


def resolve(packages: dict[str, dict[str, str]], wanted: tuple[str, ...]) -> dict[str, dict[str, str]]:
    resolved: dict[str, dict[str, str]] = {}
    pending = list(wanted)
    while pending:
        name = pending.pop()
        if name in resolved:
            continue
        info = packages.get(name)
        if info is None:
            raise RuntimeError(f"Required package not found in Termux index: {name}")
        resolved[name] = info
        pending.extend(
            dep for dep in dependency_names(info.get("Depends", ""))
            if dep not in resolved
        )
    return resolved


def download_package(info: dict[str, str], destination: pathlib.Path) -> None:
    filename = info.get("Filename")
    expected = info.get("SHA256")
    if not filename or not expected:
        raise RuntimeError(f"Incomplete package metadata for {info.get('Package', '?')}")
    url = REPO + filename
    request = urllib.request.Request(url, headers={"User-Agent": "VsStudio-toolchain-builder/1.0"})
    digest = hashlib.sha256()
    try:
        with urllib.request.urlopen(request, timeout=TIMEOUT) as response, destination.open("wb") as out:
            while chunk := response.read(1024 * 1024):
                digest.update(chunk)
                out.write(chunk)
    except Exception:
        destination.unlink(missing_ok=True)
        raise
    if digest.hexdigest().lower() != expected.lower():
        destination.unlink(missing_ok=True)
        raise RuntimeError(f"SHA256 mismatch for {info.get('Package')}")


def main() -> None:
    if OUT.exists() and OUT.stat().st_size > 1024:
        # Do not reuse an incomplete or corrupt archive.
        try:
            with tarfile.open(OUT, "r:gz") as archive:
                names = set(archive.getnames())
            normalized = {name.removeprefix("./").rstrip("/") for name in names}
            if "bin/clang" in normalized and ({"bin/ld.lld", "bin/lld"} & normalized):
                print(f"toolchain: using cached archive ({OUT.stat().st_size // 1_000_000} MB)")
                return
        except (OSError, tarfile.TarError):
            pass
        OUT.unlink(missing_ok=True)

    index = parse_index(package_index())
    selected = resolve(index, WANTED)

    with tempfile.TemporaryDirectory(prefix="vsstudio-toolchain-") as temp:
        temp_path = pathlib.Path(temp)
        extracted = temp_path / "root"
        extracted.mkdir()
        deb = temp_path / "package.deb"

        for name, info in selected.items():
            print(f"toolchain: downloading {name} {info.get('Version', '')}")
            download_package(info, deb)
            subprocess.run(
                ["dpkg-deb", "-x", str(deb), str(extracted)],
                check=True,
            )
            deb.unlink(missing_ok=True)

        usr = extracted / ROOT_IN_DEB
        clang = usr / "bin/clang"
        lld = (usr / "bin/ld.lld") if (usr / "bin/ld.lld").exists() else (usr / "bin/lld")
        if not clang.is_file() or not lld.is_file():
            raise RuntimeError(
                "Downloaded packages do not contain usr/bin/clang and usr/bin/ld.lld (or lld)"
            )

        OUT.parent.mkdir(parents=True, exist_ok=True)
        temporary_archive = OUT.with_suffix(".tgz.part")
        temporary_archive.unlink(missing_ok=True)
        try:
            with tarfile.open(temporary_archive, "w:gz") as archive:
                archive.add(usr, arcname=".", filter=lambda item: None if "/share/" in item.name else item)
            # Validate before publishing the APK asset.
            with tarfile.open(temporary_archive, "r:gz") as archive:
                names = archive.getnames()
                normalized = {name.removeprefix("./").rstrip("/") for name in names}
                if "bin/clang" not in normalized or not ({"bin/ld.lld", "bin/lld"} & normalized):
                    raise RuntimeError("Generated toolchain archive failed validation")
            temporary_archive.replace(OUT)
        finally:
            temporary_archive.unlink(missing_ok=True)

    print(f"toolchain: created {OUT} ({OUT.stat().st_size // 1_000_000} MB)")


if __name__ == "__main__":
    main()
