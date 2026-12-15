# Job delivery

The Spring Boot API saves a job with a unique sparse idempotency key and an indexed dispatchAt timestamp. Concurrent submissions with the same key return the first persisted job. The producer sends the job ID as both key and value to jobs.ready. After broker acknowledgement it clears the timestamp only for that document version. If the process crashes in between, a scanner republishes overdue dispatches after 15 seconds.

Each listener processes one record at a time. A MongoDB version check protects the QUEUED to RUNNING transition. A competing claim loses that check. Redeliveries of completed, running, cancelled, failed or retrying jobs are ignored. Kafka offsets commit after the listener returns. The worker heartbeat scheduler and timeout scan recover abandoned attempts.

Redis holds delayed job IDs scored by due time in job:delayed. MongoDB stores the due time too. A missing Redis timer can therefore add about 15 seconds of delay. The scheduler checks the persisted due time before publishing. Failed jobs retain pending dispatch state until Kafka confirms the DLQ send.

Delivery is at least once. A worker can crash after an external side effect and before completion is saved. Use the job ID as an idempotency key with external providers. Deduplicate DLQ notifications by jobId and version. The included executors simulate work.
