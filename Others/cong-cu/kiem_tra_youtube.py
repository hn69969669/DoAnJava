"""Record two YouTube syncs against a packaged Góc Tin JAR and a temporary DB."""

import argparse
from datetime import datetime, timezone
from hashlib import sha256
from html import unescape
from html.parser import HTMLParser
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
from urllib.parse import parse_qs, urlsplit
from zipfile import ZipFile

# The portable folder includes a copy of the project's verifier beside this script.
script_dir = Path(__file__).resolve().parent
if not (script_dir / "verify.py").is_file():
    sys.path.insert(0, str(script_dir.parents[1] / "Others" / "automation"))
from verify import check, find_tools, running_jar, verification_env

PUBLIC_CHANNEL = "UC_x5XG1OV2P6uZZ5FSM9Ttw"
DEMO_CHANNEL = "UC0000000000000000000000"
H2_ROW = re.compile(r"^([\w-]{11});(\d+);(.+)$", re.MULTILINE | re.ASCII)


class VideoCards(HTMLParser):
    def __init__(self, page):
        super().__init__()
        self.current = None
        self.items = {}
        self.next_page = None
        self.feed(page)

    def handle_starttag(self, tag, attributes):
        attrs = dict(attributes)
        if tag == "a" and attrs.get("rel") == "next":
            check(self.next_page is None and attrs.get("href"),
                  "Liên kết trang video kế tiếp bị trùng hoặc thiếu địa chỉ.")
            self.next_page = attrs["href"]
        if tag == "article" and "data-video-id" in attrs:
            self.current = int(attrs["data-video-id"])
            check(self.current not in self.items, "Trùng ID nội bộ trên giao diện.")
            self.items[self.current] = None
        if tag == "a" and self.current is not None:
            url = urlsplit(attrs.get("href", ""))
            if url.hostname == "www.youtube.com" and url.path == "/watch":
                video_id = parse_qs(url.query).get("v", [None])[0]
                repeated = self.items[self.current]
                check(repeated is None or repeated == video_id, "Hai liên kết trong cùng thẻ khác ID.")
                self.items[self.current] = video_id

    def handle_endtag(self, tag):
        if tag == "article":
            self.current = None


def read_database(java, working, filename, channel):
    query = ("SELECT CONCAT(video_id, ';', item_id, ';', verified_at) AS EVIDENCE "
             f"FROM youtube_metadata WHERE channel_id = '{channel}' ORDER BY video_id")
    command = [java, "-cp", "h2.jar", "org.h2.tools.Shell", "-url",
               f"jdbc:h2:file:./{filename};IFEXISTS=TRUE;ACCESS_MODE_DATA=r",
               "-user", "sa", "-password", "", "-sql", query]
    result = subprocess.run(command, cwd=working, capture_output=True, text=True, timeout=30,
                            env=verification_env(os.environ))
    check(result.returncode == 0 and "Error:" not in result.stdout, "Không đọc được H2 tạm.")
    rows = H2_ROW.findall(result.stdout)
    data = {int(item_id): {"video_id": video, "verified_at": verified.strip()}
            for video, item_id, verified in rows}
    check(len(data) == len(rows) == len({row[0] for row in rows}), "Trùng ID trong kết quả H2.")
    return data


def read_cards(get, page, expected):
    cards = {}
    next_number = 1
    while True:
        batch = VideoCards(page)
        check(batch.items, "Trang video không có thẻ sau khi đồng bộ.")
        check(not cards.keys() & batch.items.keys(), "Trùng ID video giữa các trang.")
        cards.update(batch.items)
        check(len(cards) <= expected, "Giao diện có nhiều video hơn số đồng bộ.")
        next_page = batch.next_page
        if next_page is None:
            check(len(cards) == expected, "Giao diện thiếu video đã đồng bộ.")
            linked_ids = [video for video in cards.values() if video is not None]
            check(len(set(linked_ids)) == len(linked_ids), "Trùng liên kết YouTube giữa các thẻ.")
            return cards
        # Only follow the next local page, never a jump, loop or external address.
        check(next_page == f"/videos?page={next_number}"
              and len(cards) < expected, "Liên kết phân trang video không hợp lệ.")
        next_number += 1
        page = get(next_page)


def sync(java, env, working, channel, demo, stored=False):
    profile, filename = ("demo", "demo") if demo else ("default", "normal")
    with running_jar(java, env, working, profile, publisher_timeout=90,
                     allow_youtube_key=not demo and not stored, use_stored_key=stored) as (get, post):
        page = post("/videos/sync", channel=channel)
        updated = re.search(r"Đã cập nhật (\d+) video\.", page)
        if updated is None or int(updated[1]) == 0:
            notice = re.search(r'<p class="notice" role="status">([^<]+)</p>', page)
            detail = unescape(notice[1]).strip() if notice else "Trang Video không trả thông báo."
            raise RuntimeError("Đồng bộ không báo cập nhật video. " + detail)
        expected = int(updated[1])
        cards = read_cards(get, page, expected)
    data = read_database(java, working, filename, channel)
    check(len(cards) == len(data) == expected and cards.keys() == data.keys(),
          "Số video hoặc ID nội bộ trên giao diện và H2 không khớp.")
    if not demo:
        check(all(video_id == data[item]["video_id"] for item, video_id in cards.items()),
              "ID trong liên kết YouTube không khớp H2.")
    return {record["video_id"]: {"item_id": item, "verified_at": record["verified_at"]}
            for item, record in data.items()}


def report(stage, checksum, channel, demo, **details):
    print(json.dumps({"stage": stage, "mode": "fixture" if demo else "live",
                      "jar_sha256": checksum, "channel": channel,
                      "utc": datetime.now(timezone.utc).isoformat(), **details}), flush=True)


def check_repeat(first, second, demo):
    # Fixtures are fixed. A real upload can appear or become private during the wait.
    if demo:
        check(first.keys() == second.keys(), "Danh sách video mô phỏng thay đổi giữa hai lượt.")
    shared = first.keys() & second.keys()
    check(bool(shared) and all(first[video]["item_id"] == second[video]["item_id"]
                               for video in shared), "ID nội bộ không ổn định giữa hai lượt.")
    check(all(datetime.fromisoformat(first[video]["verified_at"])
              < datetime.fromisoformat(second[video]["verified_at"]) for video in shared),
          "Mốc xác minh của video không tăng ở lượt hai.")
    return len(shared)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--channel", default=PUBLIC_CHANNEL)
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--stored-key", action="store_true",
                      help="Manual public sync using the app's local API key. Requires prior authorization.")
    mode.add_argument("--demo-check", action="store_true", help="Rehearse against local fixtures only.")
    args = parser.parse_args()
    # The fixtures use a fixed channel ID. Real IDs are validated before use in a SQL literal.
    channel = DEMO_CHANNEL if args.demo_check else args.channel
    if not re.fullmatch(r"UC[A-Za-z0-9_-]{22}", channel):
        parser.error("Channel ID phải bắt đầu bằng UC và dài 24 ký tự.")
    if not args.demo_check and not args.stored_key and not os.environ.get("YOUTUBE_API_KEY", "").strip():
        parser.error("Cần đặt YOUTUBE_API_KEY trong môi trường chạy.")
    java, _, env = find_tools()
    # Do not let host configuration override the disposable H2 or enable other integrations.
    env = {k: v for k, v in env.items() if not k.upper().startswith(("APP_", "SPRING_", "SERVER_", "GOCTIN_"))}
    with tempfile.TemporaryDirectory(prefix="goctin-youtube-") as temporary:
        working = Path(temporary)
        jar = working / "app.jar"
        shutil.copyfile(args.jar, jar)
        hashed = sha256()
        with jar.open("rb") as source:
            for chunk in iter(lambda: source.read(1024 * 1024), b""):
                hashed.update(chunk)
        checksum = hashed.hexdigest()
        with ZipFile(jar) as archive:
            library, = [name for name in archive.namelist()
                        if re.fullmatch(r"BOOT-INF/lib/h2-[^/]+\.jar", name)]
            (working / "h2.jar").write_bytes(archive.read(library))

        first = sync(java, env, working, channel, args.demo_check, args.stored_key)
        report("first_sync", checksum, channel, args.demo_check, videos=first)
        if not args.demo_check:
            print("Đã ghi lượt 1. Đợi 5 phút trước lượt 2.", file=sys.stderr, flush=True)
            time.sleep(300)
        second = sync(java, env, working, channel, args.demo_check, args.stored_key)
        common = check_repeat(first, second, args.demo_check)
        report("verified", checksum, channel, args.demo_check, common_video_count=common, videos=second)


if __name__ == "__main__":
    main()
