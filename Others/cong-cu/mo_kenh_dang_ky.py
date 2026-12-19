"""Mở đúng hồ sơ cá nhân do người dùng chọn trong trình khởi động."""
import os
import subprocess
import sys

import youtube_oauth_local as oauth


def main():
    profile = oauth.validated_profile(os.environ.get("APP_LIBRARY", "mac-dinh"))
    os.environ.setdefault("SERVER_PORT", "8096")
    if os.environ.get("GOCTIN_USE_LEGACY_CONNECTION") == "1" and profile == "youtube-ca-nhan":
        existing = oauth.vault_path(profile).parent.parent / "oauth" / (profile + ".dpapi")
        if existing.is_file() and not oauth.vault_path(profile).exists():
            try:
                return oauth.launch(profile, existing)
            except (OSError, ValueError, KeyError, oauth.BadZipFile):
                print("Không mở được kết nối cũ. Xem HUONG_DAN.md.", file=sys.stderr)
                return 1
    if oauth.vault_path(profile).exists():
        return oauth.main(["--profile", profile, "run"])
    print("Chưa kết nối Google. Mở thư viện cá nhân để đọc báo. Xem HUONG_DAN.md.", flush=True)
    java = os.path.join(os.environ["JAVA_HOME"], "bin", "java.exe") if os.environ.get("JAVA_HOME") else "java.exe"
    return subprocess.call([java, "-jar", str(oauth.JAR.relative_to(oauth.ROOT)), "--spring.profiles.active=personal",
                            "--server.address=127.0.0.1", "--GOCTIN_YOUTUBE_SYNC_ENABLED=false"], cwd=oauth.ROOT)


if __name__ == "__main__":
    sys.exit(main())
