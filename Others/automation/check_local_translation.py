"""Optional Windows check. Only public NASA RSS, temporary H2 and a loopback translator."""
import argparse
import json
import tempfile
import threading
from contextlib import contextmanager
from http.server import BaseHTTPRequestHandler, HTTPServer

from playwright.sync_api import sync_playwright, expect
from check_goal_windows import launch
from check_public_reading import sync


class Fixture(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def do_POST(self):
        body = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        if (self.path != "/translate" or set(body) != {"source", "target", "q", "format"}
                or (body["source"], body["target"], body["format"]) != ("en", "vi", "text")
                or len(body["q"]) != 2 or not all(body["q"])):
            self.send_error(400)
            return
        result = json.dumps({"translatedText": ["Tiêu đề mô phỏng", "Tóm tắt mô phỏng"]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(result)))
        self.end_headers()
        self.wfile.write(result)


@contextmanager
def provider(port):
    if port is not None:
        yield port
        return
    with HTTPServer(("127.0.0.1", 0), Fixture) as server:
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            yield server.server_port
        finally:
            server.shutdown()
            thread.join()


def main():
    parser = argparse.ArgumentParser()
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--stub", action="store_true")
    mode.add_argument("--approved-local-port", type=int,
                      help="Only an authorized, offline, cost-free LibreTranslate instance")
    args = parser.parse_args()
    with provider(args.approved_local_port) as port, tempfile.TemporaryDirectory() as root, \
            launch("CHAY_THUONG", root, translation_port=port) as origin, sync_playwright() as pw:
        browser = pw.chromium.launch(channel="msedge")
        page = browser.new_page()
        page.route("**/*", lambda route: route.continue_() if route.request.url.startswith(origin + "/") else route.abort())
        sync(page, origin, "NASA")
        page.locator(".story .headline").first.click()
        viewer = page.locator("#viewer")
        with page.expect_response("**/api/articles/*/translation") as pending:
            viewer.get_by_role("button", name="Song ngữ", exact=True).click()
        response = pending.value
        if response.status != 200:
            raise SystemExit("Translation HTTP " + str(response.status))
        result = response.json()
        for field in ("title", "summary"):
            if not result.get(field, "").strip():
                raise SystemExit("Missing " + field)
            expect(viewer).to_contain_text(result[field])
        if args.stub:
            if (result["title"], result["summary"]) != ("Tiêu đề mô phỏng", "Tóm tắt mô phỏng"):
                raise SystemExit("Unexpected fixture response")
            print("PASS stub only, NASA title + summary, Edge bilingual dialog")
        else:
            print("Local provider returned title + summary. Review Vietnamese quality separately.")
            print(result["title"], result["summary"])
        browser.close()


if __name__ == "__main__":
    main()
