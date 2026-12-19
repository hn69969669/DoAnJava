"""Enroll a local Windows user with Google OAuth; run Goctin with in-process credentials."""
import argparse
import base64
import ctypes
from ctypes import wintypes
import hashlib
from http.server import BaseHTTPRequestHandler, HTTPServer
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import time
from urllib.error import URLError
from urllib.parse import parse_qs, urlencode, urlsplit
from urllib.request import Request, urlopen
import webbrowser
from zipfile import BadZipFile, ZipFile

SCOPE = "https://www.googleapis.com/auth/youtube.readonly"
AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
TOKEN = "https://oauth2.googleapis.com/token"
ROOT = Path(__file__).resolve().parents[2]
JAR = ROOT / "goc-tin-0.1.0-SNAPSHOT.jar"
if (ROOT / "pom.xml").is_file():
    JAR = ROOT / "target" / JAR.name


class Blob(ctypes.Structure):
    _fields_ = [("size", wintypes.DWORD), ("data", ctypes.c_void_p)]


def dpapi(data, decrypt=False):
    """Windows CurrentUser DPAPI, not readable by another Windows user."""
    buffer = ctypes.create_string_buffer(data)
    source, result = Blob(len(data), ctypes.addressof(buffer)), Blob()
    crypt = ctypes.WinDLL("crypt32", use_last_error=True)
    kernel = ctypes.WinDLL("kernel32", use_last_error=True)
    fn = crypt.CryptUnprotectData if decrypt else crypt.CryptProtectData
    fn.argtypes = [ctypes.POINTER(Blob), ctypes.c_void_p, ctypes.c_void_p,
                   ctypes.c_void_p, ctypes.c_void_p, wintypes.DWORD, ctypes.POINTER(Blob)]
    fn.restype = wintypes.BOOL
    kernel.LocalFree.argtypes = [ctypes.c_void_p]
    kernel.LocalFree.restype = ctypes.c_void_p
    if not fn(ctypes.byref(source), None, None, None, None, 1, ctypes.byref(result)):
        raise OSError("Windows could not open the protected OAuth vault.")
    try:
        return ctypes.string_at(result.data, result.size)
    finally:
        if result.data:
            kernel.LocalFree(result.data)


def get_client(path):
    document = json.loads(path.read_text(encoding="utf-8-sig"))
    installed = document.get("installed", {})
    client_id, secret = installed.get("client_id"), installed.get("client_secret")
    if not isinstance(client_id, str) or not re.fullmatch(
        r"[A-Za-z0-9-]+\.apps\.googleusercontent\.com", client_id
    ) or not isinstance(secret, str) or not secret:
        raise ValueError("Choose the JSON downloaded from a Google Desktop app OAuth client.")
    return client_id, secret


def get_code(client_id, verifier, state, open_browser=webbrowser.open, timeout=180):
    result = {}

    class Callback(BaseHTTPRequestHandler):
        def log_message(self, *_):
            pass  # Never log OAuth callback query parameters.

        def do_GET(self):
            parts = urlsplit(self.path)
            params = parse_qs(parts.query)
            valid = (parts.path == "/oauth2/callback"
                     and len(params.get("state", [])) == 1
                     and secrets.compare_digest(params["state"][0].encode(), state.encode()))
            code = params.get("code", [])
            if valid and len(code) == 1 and "error" not in params:
                result["code"] = code[0]
            elif valid and "error" in params:
                result["denied"] = True
            self.send_response(200 if valid else 400)
            self.send_header("Content-Type", "text/plain; charset=utf-8")
            self.send_header("Cache-Control", "no-store")
            self.send_header("Referrer-Policy", "no-referrer")
            self.end_headers()
            self.wfile.write(b"Return to Goctin setup." if valid else b"Invalid callback.")

    with HTTPServer(("127.0.0.1", 0), Callback) as server:
        port = server.server_address[1]
        redirect = f"http://127.0.0.1:{port}/oauth2/callback"
        challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
        url = AUTH + "?" + urlencode(dict(client_id=client_id, redirect_uri=redirect,
            response_type="code", scope=SCOPE, access_type="offline", prompt="consent select_account",
            state=state, code_challenge=challenge, code_challenge_method="S256"))
        if not open_browser(url):
            raise ValueError("Could not open the browser. Check the Windows default browser.")
        deadline = time.monotonic() + timeout
        server.timeout = 1
        while not result and time.monotonic() < deadline:
            server.handle_request()
    if "code" not in result:
        raise ValueError("Google permission was declined or the window timed out.")
    return result["code"], redirect


def enroll(client_id, secret):
    verifier = secrets.token_urlsafe(48)
    code, redirect = get_code(client_id, verifier, secrets.token_urlsafe(32))
    body = urlencode(dict(client_id=client_id, client_secret=secret, code=code,
                          code_verifier=verifier, redirect_uri=redirect,
                          grant_type="authorization_code")).encode()
    with urlopen(Request(TOKEN, data=body, method="POST"), timeout=15) as response:
        data = json.loads(response.read(65536))
    refresh = data.get("refresh_token")
    if not isinstance(refresh, str) or not refresh or data.get("scope") != SCOPE:
        raise ValueError("Google did not return offline permission limited to YouTube read-only.")
    return dict(client_id=client_id, client_secret=secret, refresh_token=refresh)


def validated_profile(value):
    if not re.fullmatch(r"[a-z0-9][a-z0-9_-]{0,31}", value):
        raise argparse.ArgumentTypeError("Profile must start with a lower-case letter or digit; length 1-32.")
    return value


def vault_path(profile):
    return Path(os.environ["LOCALAPPDATA"]) / "GocTin" / "oauth-v2" / (profile + ".dpapi")


def store(vault, values):
    vault.parent.mkdir(parents=True, exist_ok=True)
    temporary = vault.with_name(vault.name + "." + secrets.token_hex(8) + ".tmp")
    try:
        with temporary.open("xb") as output:
            output.write(dpapi(json.dumps(values).encode()))
        temporary.replace(vault)
    finally:
        temporary.unlink(missing_ok=True)


def launch(profile, vault):
    if not JAR.is_file():
        raise ValueError("Build the dev JAR with Maven Wrapper before launching.")
    with ZipFile(JAR) as archive:
        if "BOOT-INF/classes/vn/goctin/video/youtube/YouTubeOAuth.class" not in archive.namelist():
            raise ValueError("Build the updated dev JAR; it must contain the OAuth integration.")
    java_home = os.environ.get("GOCTIN_JAVA_HOME") or os.environ.get("JAVA_HOME")
    java = str(Path(java_home) / "bin" / "java.exe") if java_home else "java.exe"
    check = subprocess.run([java, "-XshowSettings:properties", "-version"], capture_output=True)
    if check.returncode or not re.search(rb"java\.specification\.version\s*=\s*21\s", check.stderr):
        raise ValueError("Set JAVA_HOME to JDK 21 before launching.")
    values = json.loads(dpapi(vault.read_bytes(), decrypt=True))
    env = dict(os.environ, APP_LIBRARY=profile, GOCTIN_YOUTUBE_SYNC_ENABLED="true")
    for field in ("client_id", "client_secret", "refresh_token"):
        env["GOCTIN_YOUTUBE_OAUTH_" + field.upper()] = values[field]
    return subprocess.call([java, "-jar", str(JAR.relative_to(ROOT)), "--spring.profiles.active=personal",
                            "--server.address=127.0.0.1"], cwd=ROOT, env=env)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--profile", required=True, type=validated_profile)
    command = parser.add_subparsers(dest="command", required=True)
    setup = command.add_parser("enroll", help="Connect a Google account with read-only consent.")
    setup.add_argument("client_json", type=Path)
    command.add_parser("run", help="Launch private Goctin on loopback using your stored token.")
    command.add_parser("forget", help="Remove the local token; revoke Google access separately.")
    args = parser.parse_args(argv)
    if sys.platform != "win32":
        parser.error("This helper uses Windows current-user protection.")
    vault = vault_path(args.profile)
    try:
        if args.command == "enroll":
            store(vault, enroll(*get_client(args.client_json)))
            print("OAuth stored for this Windows user. Run again with the run subcommand.")
        elif args.command == "forget":
            vault.unlink(missing_ok=True)
            print("Local OAuth removed. Revoke app access in your Google Account if no longer needed.")
        elif args.command == "run":
            if not vault.exists():
                raise ValueError("Connect Google first with the enroll subcommand.")
            return launch(args.profile, vault)
    except (OSError, ValueError, URLError, KeyError, BadZipFile):
        print("OAuth setup/launch did not complete. Check the selected Google Desktop client, "
              "consent, JDK 21 and the dev JAR. No secret was printed.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
