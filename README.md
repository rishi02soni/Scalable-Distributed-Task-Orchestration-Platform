# Distributed Job Processing System

A Java 21 and Spring Boot API accepts jobs and exposes their status, logs and results to a React dashboard. Kafka distributes work across concurrent workers, MongoDB persists job state and pending deliveries, and Redis schedules delayed execution and retries.

## Run locally

Install Docker with Compose v2. Start from this directory.

```sh
docker compose up -d --build
docker compose ps
curl http://localhost:8080/api/v1/health
```

Wait for MongoDB, Redis and Kafka to report healthy and the API to report UP. The first build downloads several large images. Open the [dashboard](http://localhost:3000), [Swagger UI](http://localhost:8080/swagger-ui.html), [Prometheus](http://localhost:9090) or [Grafana](http://localhost:3001). Grafana defaults to admin/admin. Set GRAFANA_ADMIN_PASSWORD before first startup to override it. Look under Operations for the provisioned dashboard.

```sh
curl -X POST http://localhost:8080/api/v1/jobs \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: example-01' \
  -d '{"name":"Example","type":"CUSTOM","payload":{"action":"DEMO"}}'
```

Repeat with the same key to retrieve the same job. Read its state at GET /api/v1/jobs/{id}. Use docker compose down to stop the stack while retaining volumes.

**Upgrading a running Redis Streams deployment** — pause intake and drain queued, scheduled, retrying and running work with the old workers first. Back up MongoDB and Redis. The new listeners consume Kafka only. Existing Redis stream entries and the historical DLQ are not automatically imported. Avoid running old and new workers against the same database.

## Verify delivery

With the stack running and Python 3.10+ installed, run the smoke test. It submits four simultaneous requests with one idempotency key, a future job and a deliberately failing job. Check the last ID in the dead-letter topic.

```sh
python3 scripts/smoke.py
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server kafka:29092 --topic jobs.dlq --from-beginning --timeout-ms 5000
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh \
  --bootstrap-server kafka:29092 --describe --group worker-group
```

The console consumer exits on idle timeout. The UI shows current job counts. Use the consumer group command for actual partition offsets and broker lag.

For development, run docker compose up -d mongodb redis kafka and start the backend with Maven 3.9 and JDK 21. The default local process runs both the API and listeners. Compose separates the API and worker. Run the following from the project root.

```sh
mvn -f backend/pom.xml test
mvn -f backend/pom.xml spring-boot:run
# In another terminal
cd frontend
npm ci
npm test
npm run build
npm run dev
```

## Kubernetes

The included manifests target a development cluster with a default StorageClass and Metrics Server. Build both images and load them onto each node, or push them to your registry and edit the image references. For a local kind cluster, use the following commands.

```sh
docker build -t distributed-job-backend:latest backend
docker build -t distributed-job-frontend:latest frontend
kind load docker-image distributed-job-backend:latest distributed-job-frontend:latest
kubectl apply -f infrastructure/kubernetes/namespace.yaml
kubectl apply -f infrastructure/kubernetes/
kubectl -n job-processing get pods,hpa,pvc
kubectl -n job-processing port-forward svc/frontend-service 3000:80
```

The worker HPA targets 75% CPU with 2–10 replicas and six listeners per replica. The jobs.ready topic has 60 partitions to match the maximum listener count. CPU scaling may miss I/O-bound backlogs. Check Kafka lag and adjust capacity for the workload.

For a Prometheus Operator installation selecting PodMonitors labeled release=monitoring in this namespace, apply infrastructure/monitoring/pod-monitor.yaml. Adjust the selector label to match your installation. Import infrastructure/grafana/dashboards/jobprocessing-dashboard.json in Grafana with Prometheus as the default data source. Both roles expose /actuator/prometheus on port 8080.

The development manifests use one Kafka broker, one MongoDB instance and one Redis instance. Worker recovery does not provide high availability for those dependencies. Before public deployment, secure the API and management endpoints, enable authentication and TLS, and configure replicated storage and backups. For a managed Kafka cluster, omit the bundled broker, set KAFKA_BOOTSTRAP_SERVERS and set APP_QUEUE_REPLICAS before topic creation. Existing topics require separate reassignment.

## Measure performance

Run python3 scripts/benchmark.py --jobs 100 --clients 16 against each isolated version using identical resources, worker counts, data and job mix. Warm up first and repeat several times. The script reports batch throughput including polling time, plus mean and p95 time from creation through completion. The synthetic CUSTOM workload simulates work. Use representative production workloads for performance claims.

Throughput improvement is 100 × (new / baseline − 1). Latency reduction is 100 × (1 − new / baseline). The screenshot's 60% and 35% figures are unverified targets.

See [delivery and recovery](docs/architecture.md), [job lifecycle](docs/lifecycle.md) and [API examples](docs/api.md).
