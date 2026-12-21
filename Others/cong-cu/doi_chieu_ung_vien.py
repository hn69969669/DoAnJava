"""Compare a checkout and a release JAR with the recorded candidate checksums."""

import argparse
import hashlib
from pathlib import Path, PurePosixPath
import re
import sys


# src includes Maven main, test Java/resources and JS. Still inventory historical snapshots.
BUILD_DIRECTORIES = ("src", ".mvn", ".github", "Others/automation")
HISTORICAL_DIRECTORIES = ("automation", "Others/tests/java", "Others/tests/resources")


def checksum(path):
    digest = hashlib.sha256()
    with path.open("rb") as source:
        for block in iter(lambda: source.read(1024 * 1024), b""):
            digest.update(block)
    return digest.hexdigest()


def read_manifest(path):
    entries = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        match = re.fullmatch(r"([a-fA-F0-9]{64})  (.+)", line)
        if match is None:
            raise ValueError(f"Dòng checksum không hợp lệ trong {path.name}")
        digest, name = match.groups()
        relative = PurePosixPath(name)
        if relative.is_absolute() or relative.as_posix() != name or name == "." or (
                ".." in relative.parts or "\\" in name or ":" in name or name in entries):
            raise ValueError(f"Đường dẫn không hợp lệ hoặc bị lặp trong {path.name}: {name}")
        entries[name] = digest.lower()
    if not entries:
        raise ValueError(f"Danh sách checksum trống: {path.name}")
    return entries


def compare(root, reference):
    differences = []
    for name, expected in reference.items():
        file = (root / name).resolve()
        if not file.is_relative_to(root):
            raise ValueError(f"Tệp nằm ngoài thư mục đối chiếu: {name}")
        if not file.is_file():
            differences.append(f"THIẾU  {name}")
        elif checksum(file) != expected:
            differences.append(f"LỆCH   {name}")
    return differences


def build_files(root):
    return {file.relative_to(root).as_posix()
            for folder in BUILD_DIRECTORIES + HISTORICAL_DIRECTORIES for file in (root / folder).rglob("*")
            if file.is_file() and "__pycache__" not in file.parts}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("snapshot", type=Path, help="Folder containing both checksum manifests and the JAR.")
    parser.add_argument("checkout", type=Path, help="Source folder to compare with SNAPSHOT_FILES_SHA256.txt.")
    args = parser.parse_args()
    snapshot, checkout = args.snapshot.resolve(), args.checkout.resolve()
    if not snapshot.is_dir() or not checkout.is_dir():
        parser.error("Cần hai đường dẫn thư mục tồn tại.")
    try:
        jar = read_manifest(snapshot / "SHA256SUMS.txt")
        source = read_manifest(snapshot / "SNAPSHOT_FILES_SHA256.txt")
        jar_diff = compare(snapshot, jar)
        source_diff = compare(checkout, source)
        source_diff.extend(f"THÊM   {name}" for name in sorted(build_files(checkout) - source.keys()))
    except (OSError, ValueError) as error:
        parser.error(str(error))
    print(f"JAR: {len(jar) - len(jar_diff)}/{len(jar)} khớp SHA-256")
    print(f"Nguồn: {len(source)} tệp trong manifest, {len(source_diff)} chênh lệch")
    for difference in (*jar_diff, *source_diff):
        print(difference)
    return 1 if jar_diff or source_diff else 0


if __name__ == "__main__":
    sys.exit(main())
