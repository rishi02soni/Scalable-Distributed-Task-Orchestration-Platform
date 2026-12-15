# Lifecycle

* QUEUED includes scheduled jobs. The worker claims due jobs and increments attemptCount.
* RUNNING becomes COMPLETED when the executor returns successfully. A timeout requests interruption. Executors must cooperate with interruption.
* A failed attempt becomes RETRYING while attempts remain. Delays start at 2 seconds and double by default. A due retry returns to QUEUED.
* The existing maxRetries field counts total attempts, including the initial attempt. Exhaustion sets FAILED and publishes jobId, attempts, version and reason to jobs.dlq.
* Use POST /api/v1/jobs/{id}/retry to retry a failed job. A cancellation prevents later delivery from claiming a CANCELLED job.
