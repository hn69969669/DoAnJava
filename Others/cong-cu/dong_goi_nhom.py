"""Create and validate a portable Góc Tin team handoff from a verified build stage."""

import argparse
import hashlib
import io
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import stat
import sys
import tempfile
import unicodedata
from zipfile import ZIP_DEFLATED, ZIP_STORED, BadZipFile, ZipFile, ZipInfo


JAR = "goc-tin-0.1.0-SNAPSHOT.jar"
MANIFEST = "CHECKSUMS_SHA256.txt"
GUIDE = "Others/ban-giao-huong-dan/BAN_GIAO_NHOM_MAY_MOI.md"
HELPER = "Others/cong-cu/dong_goi_nhom.py"
README = "BAT_DAU.md"
MAX_MIB = 128
MAX_FILE = MAX_MIB * 1024**2
MAX_TOTAL = 2 * MAX_FILE
BUILD_ROOT = {"pom.xml", "mvnw", "mvnw.cmd"}
BUILD_TREES = {
    "src/main": {".css", ".html", ".java", ".js", ".MockMaker", ".sql", ".tsv", ".webp", ".xml", ".yml"},
    ".mvn": {".properties"},
    ".github": {".yml", ".yaml"},
    "Others/automation": {".json", ".py"},
    "src/test/js": {".cjs", ".mjs"},
    "src/test/java": {".java"},
    "src/test/resources": {".MockMaker", ".yml"},
}
SUPPORT_FILES = {
    ".env.example", ".gitignore", ".gitattributes", "AGENTS.md", "README.md",
    "CONTRIBUTING.md", "TIEN_DO.md", "PROMPT_TU_DONG.txt", "CHAY_DEMO.cmd",
    "CHAY_HO_SO.cmd",
    "docs/BAN_GIAO_2026-12-17.md", "Others/tai-lieu/CHAY_CLOUD.md", "docs/HUONG_DAN_HOC.md",
    "docs/KE_HOACH.md", "Others/tai-lieu/MA_TRAN_KIEM_THU.md", "Others/tai-lieu/NGHIEM_THU_M5.md",
    "docs/NGUON_DU_LIEU.md", "Others/tai-lieu/QUY_TRINH_AI.md", "docs/SAN_PHAM.md",
    "docs/THIET_KE_KY_THUAT.md", "docs/THIET_KE_SAO_LUU_KHOI_PHUC.md",
    "Others/tai-lieu/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md",
    "Others/kiem-thu/evidence/QA-02.md", "Others/kiem-thu/evidence/QA-03.md",
    "docs/hoc-tap/Huong-dan-hoc-Java-qua-Goc-Tin.pdf",
    GUIDE, HELPER, "Others/tests/python/test_dong_goi_nhom.py",
    "docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd", "docs/ban-giao/HUONG_DAN_DEMO.md",
    "docs/ban-giao/KICH_BAN_BAO_VE.md", "docs/ban-giao/PHIEU_DIEN_TAP.md",
    "Others/cong-cu/doi_chieu_ung_vien.py", "Others/cong-cu/kiem_tra_youtube.py",
    "Others/ban-giao-huong-dan/PHIEU_NGHIEM_THU_YOUTUBE.md",
}
REQUIRED_SOURCE = {
    *BUILD_ROOT, "src/main/java/vn/goctin/GocTinApplication.java",
    ".mvn/wrapper/maven-wrapper.properties", "Others/automation/verify.py",
    "src/test/resources/application-test.yml",
    "README.md", "CHAY_HO_SO.cmd",
    "docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd", GUIDE, HELPER,
}
LEGACY_LAYOUT = {
    'docs/ban-giao/dong_goi_nhom.py': 'Others/cong-cu/dong_goi_nhom.py',
    'docs/ban-giao/doi_chieu_ung_vien.py': 'Others/cong-cu/doi_chieu_ung_vien.py',
    'docs/ban-giao/kiem_tra_youtube.py': 'Others/cong-cu/kiem_tra_youtube.py',

    'automation': 'Others/automation',
    'docs/evidence': 'Others/kiem-thu/evidence',
    'docs/MA_TRAN_KIEM_THU.md': 'Others/tai-lieu/MA_TRAN_KIEM_THU.md',
    'docs/NGHIEM_THU_M5.md': 'Others/tai-lieu/NGHIEM_THU_M5.md',
    'docs/QUY_TRINH_AI.md': 'Others/tai-lieu/QUY_TRINH_AI.md',
    'docs/CHAY_CLOUD.md': 'Others/tai-lieu/CHAY_CLOUD.md',
    'docs/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md': 'Others/tai-lieu/THU_NGHIEM_TOAN_VAN_NHAN_DAN.md',
    'docs/ban-giao/BAN_GIAO_NHOM_MAY_MOI.md': 'Others/ban-giao-huong-dan/BAN_GIAO_NHOM_MAY_MOI.md',
    'docs/ban-giao/PHIEU_NGHIEM_THU_YOUTUBE.md': 'Others/ban-giao-huong-dan/PHIEU_NGHIEM_THU_YOUTUBE.md',
    'docs/ban-giao/test_dong_goi_nhom.py': 'Others/tests/python/test_dong_goi_nhom.py',
}
ROOT_ENTRIES = {JAR, README, "CHAY_DEMO_DOC_LAP.cmd", "CHAY_HO_SO.cmd",
                "tools/dong_goi_nhom.py"}
PRIVATE_NAMES = re.compile(
    r"(^\.env(?:\..*)?$|^(?:id_rsa|id_ed25519|credentials?|oauth_tokens?|tokens?)(?:\.|$)"
    r"|^client[_-]secrets?(?:[_.-]|$)|\.(?:mv\.db|trace\.db|db|sqlite(?:3)?(?:-wal|-shm)?"
    r"|pem|key|pfx|p12|jks|keystore|kdbx)(?:$|\.))", re.I)
PRIVATE_BYTES = re.compile(
    rb"-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----|"
    rb"GOCSPX-[A-Za-z0-9_-]{16,}|AIza[0-9A-Za-z_-]{35}|"
    rb"ya29\.[A-Za-z0-9_.-]{20,}|1//[A-Za-z0-9_-]{30,}|gh[opsu]_[A-Za-z0-9]{36,}")
INVALID_WIN = re.compile(r'[:<>|"?*\\\x00-\x1f]|^(?:CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\.|$)', re.I)
HEX = re.compile(r"[0-9a-f]{64}")
EXCLUDED_PARTS = {".git", ".ssh", ".aws", ".codex", ".idea", ".vscode", "node_modules"}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def hash_bytes(content):
    return hashlib.sha256(content).hexdigest()


def safe_name(name):
    rel = PurePosixPath(name)
    require(name != "." and rel.as_posix() == name and not rel.is_absolute()
            and ".." not in rel.parts and all(not INVALID_WIN.search(p) and p[-1] not in " ."
                                               for p in rel.parts),
            "Đường dẫn không an toàn hoặc không dùng được trên Windows.")
    require(all(p == ".env.example" or not PRIVATE_NAMES.search(p) for p in rel.parts),
            "Từ chối tên tệp bí mật, khóa hoặc cơ sở dữ liệu.")
    require(not EXCLUDED_PARTS.intersection(map(str.casefold, rel.parts)),
            "Từ chối thư mục bộ nhớ đệm, riêng tư hoặc dữ liệu công cụ.")
    return rel


def path_key(name):
    return unicodedata.normalize("NFC", name).casefold()


def whitelisted(name, *, legacy=False):
    if name in ROOT_ENTRIES:
        return True
    if name.startswith("source/"):
        candidate = name.removeprefix("source/")
        if legacy:
            if candidate.startswith("src/test/"):
                return PurePosixPath(candidate).suffix in {".java", ".MockMaker", ".yml"}
            for before, after in LEGACY_LAYOUT.items():
                if candidate == before or candidate.startswith(before + "/"):
                    candidate = after + candidate[len(before):]
                    break
        # Releases between the original and standard Maven layouts used Others/tests.
        if candidate.startswith(("Others/tests/java/", "Others/tests/resources/")):
            candidate = "src/test/" + candidate.removeprefix("Others/tests/")
        return source_allowed(candidate)
    return False


def build_allowed(name):
    rel = PurePosixPath(name)
    return name in BUILD_ROOT or "__pycache__" not in rel.parts and any(
        name.startswith(prefix + "/") and rel.suffix in suffixes
        for prefix, suffixes in BUILD_TREES.items())


def source_allowed(name):
    return build_allowed(name) or name in SUPPORT_FILES


def regular(path):
    info = path.lstat()
    attrs = getattr(info, "st_file_attributes", 0)
    require(not path.is_symlink() and not attrs & getattr(stat, "FILE_ATTRIBUTE_REPARSE_POINT", 0),
            "Từ chối liên kết hoặc junction trong đầu vào.")
    return info


def read_disk(base, name):
    rel = safe_name(name)
    for i in range(len(rel.parts)):
        current = base.joinpath(*rel.parts[:i + 1])
        info = regular(current)
    require(stat.S_ISREG(info.st_mode) and info.st_size <= MAX_FILE,
            f"Tệp không thường hoặc quá lớn: {name}")
    with current.open("rb") as source:
        data = source.read(info.st_size + 1)
    require(len(data) == info.st_size, f"Tệp đổi kích thước khi đọc: {name}")
    return data


def check_content(name, content):
    # Signature checks are guardrails, not a substitute for reviewing the whitelist.
    if not name.endswith((".webp", ".pdf", ".class")):
        require(not PRIVATE_BYTES.search(content),
                f"Nội dung có mẫu khóa hoặc token thật; dừng tạo bản chia sẻ: {name}")
    if name.endswith(".env.example"):
        public_values = {"SERVER_PORT", "APP_SYNC_SCHEDULED_ENABLED"}
        for line in content.decode("utf-8").splitlines():
            if line.strip() and not line.lstrip().startswith("#"):
                key, sep, value = line.partition("=")
                require(sep and (not value.strip() or key.strip() in public_values),
                        "Không đóng gói giá trị cá nhân trong .env.example.")


def build_members(root, include_ci=True):
    names = set(BUILD_ROOT)
    for folder in BUILD_TREES:
        if folder == ".github" and not include_ci:
            continue
        directory = root / folder
        if folder == ".github" and not directory.exists():
            continue
        require(stat.S_ISDIR(regular(directory).st_mode), f"Thiếu thư mục build {folder}")
        for parent, dirs, files in os.walk(directory):
            parent = Path(parent)
            for item in list(dirs):
                regular(parent / item)
                if item == "__pycache__":
                    dirs.remove(item)
            for filename in files:
                file = parent / filename
                name = file.relative_to(root).as_posix()
                safe_name(name)
                require(build_allowed(name), f"Tệp ngoài danh mục trong thư mục build: {name}")
                regular(file)
                names.add(name)
    return names


def jar_check(data, pom, stage=None):
    with ZipFile(io.BytesIO(data)) as archive:
        seen = set()
        total = 0
        for info in archive.infolist():
            name = info.filename.rstrip("/")
            safe_name(name)
            key = path_key(name)
            total += info.file_size
            require(key not in seen and total <= MAX_TOTAL and info.file_size <= MAX_FILE
                    and not stat.S_ISLNK(info.external_attr >> 16),
                    "JAR có đường dẫn trùng, liên kết hoặc dung lượng không an toàn.")
            seen.add(key)
            if not info.is_dir() and name.startswith("BOOT-INF/classes/") and not name.endswith(".class"):
                check_content(name, archive.read(info))
        require(archive.testzip() is None, "JAR lỗi CRC.")
        manifest = archive.read("META-INF/MANIFEST.MF").decode("utf-8")
        require("Start-Class: vn.goctin.GocTinApplication" in manifest
                and "Build-Jdk-Spec: 21" in manifest
                and "BOOT-INF/classes/vn/goctin/GocTinApplication.class" in archive.namelist(),
                "Không phải JAR Góc Tin build bằng JDK 21.")
        require(archive.read("META-INF/maven/vn.goctin/goc-tin/pom.xml") == pom,
                "pom.xml trong JAR khác với nguồn bàn giao.")
        if stage is not None:
            prefix = "BOOT-INF/classes/"
            packaged = {n.removeprefix(prefix) for n in archive.namelist()
                        if n.startswith(prefix) and not n.endswith("/")}
            built = set()
            output = stage / "target/classes"
            require(stat.S_ISDIR(regular(output).st_mode), "Thiếu target/classes của lượt build đã kiểm thử.")
            for parent, dirs, files in os.walk(output):
                parent = Path(parent)
                for item in dirs:
                    regular(parent / item)
                for item in files:
                    name = (parent / item).relative_to(output).as_posix()
                    require(name in packaged and archive.read(prefix + name) == read_disk(output, name),
                            f"Nội dung JAR khác lớp/tài nguyên vừa build: {name}")
                    built.add(name)
            require(built == packaged, "Danh sách lớp/tài nguyên trong JAR khác target/classes.")


def check_bundle(path, expected_sha=None):
    with ZipFile(path) as archive:
        present = set(archive.namelist())
        legacy = "source/automation/verify.py" in present and "source/Others/automation/verify.py" not in present
        if legacy:
            require("source/docs/ban-giao/BAN_GIAO_NHOM_MAY_MOI.md" in present,
                    "Không xác định được định dạng gói cũ.")
        files = {}
        keys = set()
        total = 0
        for info in archive.infolist():
            name = info.filename
            safe_name(name)
            key = path_key(name)
            total += info.file_size
            require((name == MANIFEST or whitelisted(name, legacy=legacy)) and key not in keys and not info.is_dir()
                    and not stat.S_ISLNK(info.external_attr >> 16)
                    and info.file_size <= MAX_FILE and total <= MAX_TOTAL,
                    "ZIP có tệp ngoài danh mục, trùng tên, liên kết hoặc quá giới hạn.")
            files[name] = info
            keys.add(key)
        guide = "docs/ban-giao/BAN_GIAO_NHOM_MAY_MOI.md" if legacy else GUIDE
        helper = "docs/ban-giao/dong_goi_nhom.py" if legacy else HELPER
        required = REQUIRED_SOURCE if not legacy else (
            REQUIRED_SOURCE - {GUIDE, HELPER, "Others/automation/verify.py", "src/test/resources/application-test.yml"}
            | {guide, helper, "automation/verify.py"})
        profile = "src/test/resources/application-test.yml"
        prior = "Others/tests/resources/application-test.yml"
        if not legacy and f"source/{prior}" in present and f"source/{profile}" not in present:
            require(not any(n.startswith("source/src/test/") for n in present), "Gói trộn thư mục kiểm thử.")
            required = required - {profile} | {prior}
        elif not legacy:
            require(not any(n.startswith(("source/Others/tests/java/", "source/Others/tests/resources/")) for n in present),
                    "Gói trộn thư mục kiểm thử.")
        require({MANIFEST, *ROOT_ENTRIES, *(f"source/{p}" for p in required)} <= files.keys(),
                "ZIP thiếu tệp bàn giao bắt buộc.")
        checksums = {}
        for line in archive.read(MANIFEST).decode("utf-8").splitlines():
            digest, sep, name = line.partition("  ")
            require(sep and HEX.fullmatch(digest) and name not in checksums, "Manifest không hợp lệ.")
            checksums[name] = digest
        require(checksums.keys() == files.keys() - {MANIFEST}, "Manifest không liệt kê đúng toàn bộ ZIP.")
        for name, digest in checksums.items():
            data = archive.read(files[name])
            require(hash_bytes(data) == digest, f"SHA-256 không khớp: {name}")
            if name != JAR:
                check_content(name, data)
        require(
            all(checksums[a] == checksums[b] for a, b in (
                ("tools/dong_goi_nhom.py", f"source/{helper}"),
                (README, f"source/{guide}"),
                ("CHAY_HO_SO.cmd", "source/CHAY_HO_SO.cmd"),
                ("CHAY_DEMO_DOC_LAP.cmd", "source/docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd"),
            )),
            "Launcher, hướng dẫn hoặc công cụ bên ngoài khác bản trong source.")
        jar_check(archive.read(JAR), archive.read("source/pom.xml"))
    if expected_sha is not None:
        with path.open("rb") as file:
            digest = hashlib.sha256()
            for block in iter(lambda: file.read(1024**2), b""):
                digest.update(block)
        require(digest.hexdigest() == expected_sha, "SHA-256 toàn bộ ZIP không khớp mã người gửi.")
    return checksums[JAR], len(checksums)


def write_zip(archive, name, content):
    info = ZipInfo(name)
    mode = 0o755 if name == "source/mvnw" else 0o644
    info.external_attr = (stat.S_IFREG | mode) << 16
    info.create_system = 3
    archive.writestr(info, content, compress_type=ZIP_STORED if name == JAR else ZIP_DEFLATED)


def make_bundle(root, stage, outdir):
    build = build_members(root)
    stage_build = build_members(stage, include_ci=False)
    require(stage_build == {p for p in build if not p.startswith(".github/")},
            "Danh sách tệp build không trùng giữa nguồn và thư mục stage.")
    sources = build | {p for p in SUPPORT_FILES if os.path.lexists(root / p)}
    require(REQUIRED_SOURCE <= sources, "Thiếu tệp nguồn bắt buộc.")
    jar = read_disk(stage, f"target/{JAR}")
    jar_check(jar, read_disk(root, "pom.xml"), stage)
    jar_sha = hash_bytes(jar)
    outdir.mkdir(parents=True, exist_ok=True)
    dest = outdir / f"Goc-Tin-nhom-{jar_sha[:12]}.zip"
    require(not os.path.lexists(dest), "Gói đã tồn tại; không ghi đè.")
    with tempfile.TemporaryDirectory(prefix="goctin-portable-", dir=outdir) as temporary:
        candidate = Path(temporary) / "candidate.zip"
        hashes = {JAR: jar_sha}
        with ZipFile(candidate, "w") as archive:
            write_zip(archive, JAR, jar)
            del jar
            for name in sorted(sources):
                data = read_disk(root, name)
                if name in stage_build:
                    require(data == read_disk(stage, name), f"Nguồn đã đổi sau build: {name}")
                check_content(name, data)
                entry = f"source/{name}"
                hashes[entry] = hash_bytes(data)
                write_zip(archive, entry, data)
                other = {
                    GUIDE: README, HELPER: "tools/dong_goi_nhom.py", "CHAY_HO_SO.cmd": "CHAY_HO_SO.cmd",
                    "docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd": "CHAY_DEMO_DOC_LAP.cmd",
                }.get(name)
                if other:
                    hashes[other] = hashes[entry]
                    write_zip(archive, other, data)
            manifest = "".join(f"{hv}  {name}\n" for name, hv in sorted(hashes.items()))
            write_zip(archive, MANIFEST, manifest.encode("utf-8"))
        check_bundle(candidate)
        # Exclusive create prevents overwriting another release. Do not touch any existing package.
        with candidate.open("rb") as source:
            with dest.open("xb") as output:
                try:
                    shutil.copyfileobj(source, output)
                    output.flush()
                except BaseException:
                    output.close()
                    dest.unlink()
                    raise
    return dest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    sub = parser.add_subparsers(dest="command", required=True)
    make = sub.add_parser("make", help="Build the ZIP using a tested stage and the source checkout.")
    make.add_argument("--root", type=Path, default=Path.cwd())
    make.add_argument("--stage", type=Path, required=True)
    make.add_argument("--output-dir", type=Path, required=True)
    verify = sub.add_parser("check", help="Read/reject a ZIP without extracting it.")
    verify.add_argument("zip", type=Path)
    verify.add_argument("--sha256", type=str.lower, help="Optional whole-ZIP hash issued by the sender.")
    args = parser.parse_args()
    try:
        if args.command == "make":
            path = make_bundle(args.root.resolve(), args.stage.resolve(), args.output_dir.resolve())
            print(path)
            expected = None
        else:
            path = args.zip
            expected = args.sha256
            require(expected is None or HEX.fullmatch(expected), "SHA-256 phải có đúng 64 chữ số hex.")
        jar_sha, total = check_bundle(path, expected)
        print(f"PASS: {total} tệp đúng SHA-256; JAR {jar_sha}")
    except (BadZipFile, KeyError, OSError, RuntimeError, UnicodeError, ValueError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
