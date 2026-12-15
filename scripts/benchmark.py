"""Compare identical isolated deployments with the same job count and concurrency."""
import argparse
import json
import math
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime

parser = argparse.ArgumentParser()
parser.add_argument("--api", default="http://localhost:8080/api/v1")
parser.add_argument("--jobs", type=int, default=100)
parser.add_argument("--clients", type=int, default=16)
args = parser.parse_args()
url = args.api + "/jobs"

def fetch(path="", data=None):
    req = urllib.request.Request(url + path, data, {"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as response:
        return json.load(response)["data"]

def submit(i):
    return fetch(data=json.dumps({"type": "CUSTOM", "name": f"benchmark-{i}"}).encode())["id"]

def instant(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00"))

with ThreadPoolExecutor(args.clients) as clients:
    start = time.monotonic()
    pending = set(clients.map(submit, range(args.jobs)))
    if len(pending) != args.jobs:
        raise RuntimeError("Unexpected duplicate job IDs")
    durations = []
    while pending:
        if time.monotonic() - start > 600:
            raise TimeoutError(f"{len(pending)} jobs outstanding")
        for job in clients.map(fetch, ["/" + key for key in pending]):
            if job["status"] in ("FAILED", "CANCELLED"):
                raise RuntimeError(job["id"])
            if job["status"] == "COMPLETED":
                pending.remove(job["id"])
                durations.append((instant(job["completedAt"]) - instant(job["createdAt"])).total_seconds())
        if pending:
            time.sleep(0.5)
elapsed = time.monotonic() - start
durations.sort()
print(json.dumps({"jobs": len(durations), "jobs_per_second": len(durations) / elapsed,
                  "mean_seconds": sum(durations) / len(durations),
                  "p95_seconds": durations[math.ceil(0.95 * len(durations)) - 1]}, indent=2))
