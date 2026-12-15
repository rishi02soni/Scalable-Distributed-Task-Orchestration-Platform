"""Run against a local test deployment. Creates successful and failed jobs."""
import json
import os
import time
import uuid
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timedelta, timezone

base = os.getenv("API", "http://localhost:8080/api/v1") + "/jobs"

def request(path="", body=None, key=""):
    headers = {"Content-Type": "application/json"}
    if key:
        headers["Idempotency-Key"] = key
    data = None if body is None else json.dumps(body).encode()
    with urllib.request.urlopen(urllib.request.Request(base + path, data, headers), timeout=30) as response:
        return json.load(response)["data"]

def wait(job, status, attempts):
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        current = request("/" + job["id"])
        if current["status"] == status:
            assert current["attemptCount"] == attempts, current
            print(job["id"], status, attempts)
            return
        time.sleep(0.5)
    raise AssertionError(current)

key = str(uuid.uuid4())
body = {"type": "CUSTOM", "name": "Smoke test"}
with ThreadPoolExecutor(4) as pool:
    copies = list(pool.map(lambda _: request(body=body, key=key), range(4)))
assert len({job["id"] for job in copies}) == 1, copies
wait(copies[0], "COMPLETED", 1)
due = datetime.now(timezone.utc) + timedelta(seconds=5)
scheduled = request(body=dict(body, scheduledAt=due.isoformat()))
time.sleep(1)
assert request("/" + scheduled["id"])["status"] == "QUEUED"
wait(scheduled, "COMPLETED", 1)
failed = request(body=dict(body, maxRetries=2, payload={"simulateFailure": True}))
wait(failed, "FAILED", 2)
print("Check jobs.dlq for", failed["id"])
