"""Run with python -B -m unittest discover -s Others/tests/python -p test_dong_goi_nhom.py."""

import io
from pathlib import Path
import shutil
import tempfile
import sys
import unittest
from zipfile import ZipFile

sys.path.insert(0, str(Path(__file__).resolve().parents[3] / "Others" / "cong-cu"))
from dong_goi_nhom import (
    GUIDE, HELPER, JAR, check_bundle, hash_bytes, make_bundle, safe_name,
)


class PortableHandoffTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        home = Path(temp.name)
        self.root = home / "Góc Tin nguồn"
        self.stage = home / "Góc Tin build"
        self.out = home / "Góc Tin bàn giao"
        self.build = {
            "pom.xml": b"<project/>", "mvnw": b"sh", "mvnw.cmd": b"cmd",
            "src/main/java/vn/goctin/GocTinApplication.java": b"class GocTinApplication{}",
            "src/test/resources/application-test.yml": b"fixture: true",
            "src/test/java/FixtureTest.java": b"class FixtureTest{}",
            "src/test/js/player.test.mjs": b"// test",
            "src/test/js/history.test.cjs": b"// test",
            "Others/automation/verify.py": b"pass",
            ".mvn/wrapper/maven-wrapper.properties": b"wrapperVersion=3.9.11",
        }
        for path, content in self.build.items():
            self.write(self.root, path, content)
            self.write(self.stage, path, content)
        for path in ("README.md", GUIDE, HELPER, "CHAY_HO_SO.cmd",
                     "docs/ban-giao/CHAY_DEMO_DOC_LAP.cmd"):
            self.write(self.root, path, b"text")
        self.write(self.root, ".github/workflows/java-ci.yml", b"name: fixture")
        self.write(self.root, ".env.example", b"SERVER_PORT=8080\nYOUTUBE_API_KEY=\n")
        self.write(self.root, "client_secret_unsafe.json", b"test fixture must not be copied")
        self.write(self.root, "target/GocTin-Doc-Xem/data/private.mv.db", b"local data")
        self.write(self.root, "MO_GOC_TIN_CA_NHAN.cmd", b"owner only")
        self.write(self.root, "docs/ban-giao/mo_kenh_dang_ky.py", b"owner only")
        self.write(self.root, "docs/khong_chia_se.md", b"unlisted")
        self.write_jar()

    def write(self, root, name, data):
        path = root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)

    def write_jar(self, extra=None, pom=None):
        jar = io.BytesIO()
        with ZipFile(jar, "w") as archive:
            archive.writestr("META-INF/MANIFEST.MF",
                             "Build-Jdk-Spec: 21\r\nStart-Class: vn.goctin.GocTinApplication\r\n")
            archive.writestr("BOOT-INF/classes/vn/goctin/GocTinApplication.class", b"fixture")
            archive.writestr("META-INF/maven/vn.goctin/goc-tin/pom.xml", pom or self.build["pom.xml"])
            if extra:
                archive.writestr(extra, b"private fixture")
        self.write(self.stage, f"target/{JAR}", jar.getvalue())
        self.write(self.stage, "target/classes/vn/goctin/GocTinApplication.class", b"fixture")

    def pack(self):
        return make_bundle(self.root, self.stage, self.out)

    def assert_no_zip(self):
        self.assertFalse(list(self.out.glob("*.zip")))

    def test_contains_only_portable_files_and_is_byte_stable(self):
        path = self.pack()
        _, total = check_bundle(path, hash_bytes(path.read_bytes()))
        with ZipFile(path) as archive:
            names = archive.namelist()
        self.assertEqual(len(names), total + 1)
        self.assertIn(JAR, names)
        for file in self.build:
            self.assertIn("source/" + file, names)
        self.assertIn("BAT_DAU.md", names)
        self.assertIn("source/.github/workflows/java-ci.yml", names)
        self.assertFalse(any("private" in name or name.endswith("khong_chia_se.md")
                             or "MO_GOC_TIN_CA_NHAN" in name or "mo_kenh_dang_ky.py" in name
                             or "client_secret" in name for name in names))
        with self.assertRaisesRegex(ValueError, "đã tồn tại"):
            self.pack()
        other = make_bundle(self.root, self.stage, self.out.parent / "second")
        self.assertEqual(path.read_bytes(), other.read_bytes())

    def test_accepts_prior_others_test_layout_with_verified_checksums(self):
        with ZipFile(self.pack()) as source:
            files = {n.replace("source/src/test/", "source/Others/tests/"): source.read(n)
                     for n in source.namelist() if not n.startswith("source/src/test/js/") and n != "CHECKSUMS_SHA256.txt"}
        old = self.out / "prior.zip"
        with ZipFile(old, "w") as dest:
            for name, data in files.items():
                dest.writestr(name, data)
            dest.writestr("CHECKSUMS_SHA256.txt",
                          "".join(f"{hash_bytes(data)}  {name}\n" for name, data in files.items()))
        check_bundle(old)

    def test_rejects_build_bytes_or_file_set_drift(self):
        self.write(self.stage, "Others/automation/verify.py", b"lost")
        with self.assertRaisesRegex(ValueError, "Nguồn đã đổi"):
            self.pack()
        self.write(self.stage, "Others/automation/verify.py", self.build["Others/automation/verify.py"])
        self.write(self.stage, "src/main/java/vn/goctin/Extra.java", b"class Extra{}")
        with self.assertRaisesRegex(ValueError, "Danh sách tệp build"):
            self.pack()
        self.assert_no_zip()

    def test_rejects_credential_and_database_names_in_source(self):
        for name in ("src/test/resources/client_secret_example.json", "src/test/resources/run.mv.db"):
            with self.subTest(name=name):
                self.write(self.root, name, b"dummy")
                with self.assertRaisesRegex(ValueError, "bí mật"):
                    self.pack()
                (self.root / name).unlink()
        self.assert_no_zip()

    def test_rejects_unknown_build_types_not_silently_drops_them(self):
        self.write(self.root, "src/test/resources/something.txt", b"not enabled")
        with self.assertRaisesRegex(ValueError, "ngoài danh mục"):
            self.pack()
        self.assert_no_zip()

    def test_rejects_secret_signature_without_exposing_secret(self):
        pretend_key = b"AIza" + b"X" * 35
        self.write(self.root, "README.md", pretend_key)
        with self.assertRaisesRegex(ValueError, "token thật") as failed:
            self.pack()
        self.assertNotIn(pretend_key.decode(), str(failed.exception))
        self.assert_no_zip()

    def test_rejects_any_nonblank_optional_secret_template_value(self):
        self.write(self.root, ".env.example", b"YOUTUBE_API_KEY=local-test-only\n")
        with self.assertRaisesRegex(ValueError, "giá trị cá nhân"):
            self.pack()
        self.assert_no_zip()

    def test_rejects_bad_jar_metadata_or_embedded_local_db(self):
        self.write_jar(pom=b"<different/>")
        with self.assertRaisesRegex(ValueError, "pom.xml"):
            self.pack()
        self.write_jar(extra="BOOT-INF/classes/old.mv.db")
        with self.assertRaisesRegex(ValueError, "bí mật"):
            self.pack()
        self.assert_no_zip()

    def test_rejects_stale_jar_even_if_pom_matches(self):
        self.write(self.stage, "target/classes/vn/goctin/GocTinApplication.class", b"new bytes")
        with self.assertRaisesRegex(ValueError, "khác lớp/tài nguyên"):
            self.pack()
        self.assert_no_zip()

    def test_zip_tamper_and_wrong_out_of_band_hash_rejected(self):
        path = self.pack()
        with self.assertRaisesRegex(ValueError, "toàn bộ ZIP"):
            check_bundle(path, "a" * 64)
        altered = self.out / "altered.zip"
        with ZipFile(path) as src, ZipFile(altered, "w") as dest:
            for name in src.namelist():
                dest.writestr(name, b"fake guide" if name == "BAT_DAU.md" else src.read(name))
        with self.assertRaisesRegex(ValueError, "SHA-256 không khớp"):
            check_bundle(altered)
        shutil.copyfile(path, altered)
        with ZipFile(altered, "a") as dest:
            dest.writestr("extra.bin", b"garbage")
        with self.assertRaisesRegex(ValueError, "ngoài danh mục"):
            check_bundle(altered)

    def test_rejects_paths_not_safe_to_extract(self):
        for name in ("../secret", "/etc/passwd", "source/../../README", "C:/evil",
                     "source/AUX.txt", "source/end.", "source/.git/config", "source\\evil"):
            with self.subTest(name=name), self.assertRaises(ValueError):
                safe_name(name)


if __name__ == "__main__":
    unittest.main()
