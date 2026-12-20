"""Run approved verification cards, or opt in to isolated Codex CLI coding."""
import argparse
import datetime
import json
import os
from pathlib import Path
import re
import shutil
import signal
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
BACKLOG = ROOT / "Others/automation/backlog.json"
STATE = ROOT / "Others/automation/completed.json"
OUTPUT = ROOT / "Others/kiem-thu/logs"
TEST_PATHS = ("src/test/java/", "src/test/resources/", "src/test/js/", "Others/tests/python/")
SAFE_PATHS = {*TEST_PATHS, "src/main/", "docs/", "Others/kiem-thu/evidence/"}


def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))


def load_cards():
    schema = read_json(BACKLOG)
    if schema.get("schema") != 1:
        raise ValueError("Unsupported backlog schema.")
    tasks = schema["tasks"]
    table = {task["id"]: task for task in tasks}
    if len(table) != len(tasks):
        raise ValueError("Duplicate card IDs.")
    for task in tasks:
        if not re.fullmatch(r"[A-Z][A-Z0-9-]{1,35}", task["id"]):
            raise ValueError("Bad task ID.")
        kind = task["kind"]
        if kind not in {"verify", "agent", "manual"}:
            raise ValueError("Invalid execution mode.")
        if kind == "agent" and (not task.get("paths") or not set(task["paths"]).issubset(SAFE_PATHS)):
            raise ValueError("Invalid agent scope.")
        if kind == "manual" and not task.get("gate"):
            raise ValueError("Manual card requires a gate.")
        for dependency in task["needs"]:
            if dependency not in table or table[dependency]["priority"] >= task["priority"]:
                raise ValueError("Dependency missing or priority order invalid.")
    return sorted(tasks, key=lambda t: (t["priority"], t["id"]))


def choose(tasks, done, allow_agent=False):
    return next((t for t in tasks if t["id"] not in done and
                 (t["kind"] == "verify" or (allow_agent and t["kind"] == "agent"))
                 and all(required in done for required in t["needs"])), None)


def state_write(done):
    temp = STATE.with_suffix(".tmp")
    temp.write_text(json.dumps(done, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    temp.replace(STATE)


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True, encoding="utf-8").strip()


def changed():
    entries = subprocess.check_output(["git", "status", "--porcelain=v1", "-z", "--no-renames",
                                       "--untracked-files=all"], cwd=ROOT, text=True, encoding="utf-8")
    return [item[3:] for item in entries.split("\0") if len(item) > 3]


def process(args, log, limit, prompt=None):
    with log.open("wb") as output:
        kwargs = {"start_new_session": True} if os.name != "nt" else {}
        child = subprocess.Popen(args, cwd=ROOT, stdout=output, stderr=subprocess.STDOUT,
                                 stdin=subprocess.PIPE if prompt is not None else subprocess.DEVNULL, **kwargs)
        try:
            child.communicate(None if prompt is None else prompt.encode("utf-8"), timeout=limit)
            return child.returncode == 0
        except (subprocess.TimeoutExpired, KeyboardInterrupt):
            if child.poll() is None:
                if os.name == "nt":
                    subprocess.run(["taskkill", "/pid", str(child.pid), "/t", "/f"], capture_output=True, check=False)
                else:
                    os.killpg(child.pid, signal.SIGKILL)
                child.wait()
            return False


def agent_preflight():
    if os.name == "nt" or not shutil.which("codex"):
        raise RuntimeError("--agent needs Codex CLI on a dedicated Linux workspace.")
    if os.environ.get("OPENAI_API_KEY") or os.environ.get("CODEX_API_KEY"):
        raise RuntimeError("Unset API keys; this workflow does not opt into paid API execution.")
    if not git("branch", "--show-current").startswith("ai/") or changed():
        raise RuntimeError("Use a clean dedicated ai/* branch; never run on the working main branch.")
    if not git("config", "user.name") or not git("config", "user.email"):
        raise RuntimeError("Set a local Git identity for checkpoints.")
    auth = subprocess.run(["codex", "login", "status"], check=True, cwd=ROOT,
                          timeout=20, capture_output=True, text=True)
    if "chatgpt" not in (auth.stdout + auth.stderr).lower():
        raise RuntimeError("This runner requires a verified ChatGPT CLI login, not API billing.")


def run(args, tasks, done):
    if args.agent:
        agent_preflight()
    OUTPUT.mkdir(exist_ok=True)
    lock = OUTPUT / "runner.lock"
    try:
        lock.mkdir()
    except FileExistsError as exc:
        raise RuntimeError("An active or interrupted run owns runner.lock. Do not start a duplicate.") from exc
    try:
        if read_json(STATE) != done:
            raise RuntimeError("Queue changed before start. Run status again.")
        for _ in range(args.max_cards):
            card = choose(tasks, done, args.agent)
            if card is None:
                print("STOP: no eligible tasks in the approved execution mode.")
                return 0
            card_id = card["id"]
            log = lock.parent / f"{card_id}-verify.log"
            verification = [sys.executable, str(ROOT / "Others/automation/verify.py")]
            if args.offline:
                verification.append("--offline")
            print(f"RUN {card_id}", flush=True)
            paths = []
            if card["kind"] == "agent":
                original_head = git("rev-parse", "HEAD")
                evidence = f"Others/kiem-thu/evidence/{card_id}.md"
                prompt = (
                    "Read AGENTS.md and Others/tai-lieu/QUY_TRINH_AI.md. Implement exactly one card. "
                    "Do not commit, change branches, edit Others/automation/ or access services, credentials or production. "
                    "Keep changes only in the allowed prefixes and write factual evidence to " + evidence
                    + ". Run appropriate checks and report any blocker rather than changing scope.\n"
                    + json.dumps(card, ensure_ascii=False))
                model_log = lock.parent / f"{card_id}-agent.log"
                if not process(["codex", "-a", "never", "exec", "-s", "workspace-write", "-"],
                               model_log, 35 * 60, prompt):
                    print("STOP: agent failed or timed out. Current changes kept for review.")
                    return 1
                paths = changed()
                if git("rev-parse", "HEAD") != original_head or not git("branch", "--show-current").startswith("ai/"):
                    raise RuntimeError("Agent changed Git history or branch; no checkpoint created.")
                if (evidence not in paths or not any(p.startswith(TEST_PATHS) for p in paths)
                        or any(not any(p.startswith(prefix) for prefix in card["paths"]) for p in paths)):
                    raise RuntimeError("Changes do not match task scope/evidence; no checkpoint created.")
                subprocess.run(["git", "diff", "--check"], cwd=ROOT, check=True)
            if not process(verification, log, 13 * 60):
                print(f"STOP: verify failed; see {log.relative_to(ROOT)}")
                return 1
            done[card_id] = {"status": "verified", "utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
                             "log": log.relative_to(ROOT).as_posix()}
            state_write(done)
            if args.agent:
                subprocess.run(["git", "add", "--", "Others/automation/completed.json", *paths], cwd=ROOT, check=True)
                subprocess.run(["git", "diff", "--cached", "--check"], cwd=ROOT, check=True)
                subprocess.run(["git", "commit", "-m", "Verify " + card_id], cwd=ROOT, check=True)
            print(f"PASS {card_id}", flush=True)
        return 0
    finally:
        lock.rmdir()


def main():
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("command", choices=["status", "run"], default="status", nargs="?")
    p.add_argument("--agent", action="store_true", help="Explicitly allow coding tasks on this Linux ai/* branch.")
    p.add_argument("--offline", action="store_true", help="Resolve Maven from cache only (not a Codex networking setting).")
    p.add_argument("--max-cards", type=int, choices=range(1, 6), default=3)
    args = p.parse_args()
    tasks, done = load_cards(), read_json(STATE)
    if args.command == "status":
        for card in tasks:
            condition = ("verified" if card["id"] in done else "manual: " + card["gate"]
                         if card["kind"] == "manual" else "pending")
            print(card["id"], condition)
        next_task = choose(tasks, done, args.agent)
        print("NEXT:", next_task["id"] if next_task else "none")
        return 0
    return run(args, tasks, done)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.stderr.reconfigure(encoding="utf-8")
    try:
        sys.exit(main())
    except (ValueError, RuntimeError, OSError, subprocess.SubprocessError) as err:
        print("STOP:", err, file=sys.stderr)
        sys.exit(1)
