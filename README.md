
# Scalable-Distributed-Task-Orchestration-Platform

A scalable, fault-tolerant distributed task orchestration platform built to handle asynchronous job execution, concurrent processing, automated retries, and real-time system monitoring.

![Java](https://img.shields.io/badge/Java-21-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-Backend-6DB33F?logo=springboot)
![Kafka](https://img.shields.io/badge/Apache_Kafka-Event_Streaming-black?logo=apachekafka)
![Redis](https://img.shields.io/badge/Redis-Caching-red?logo=redis)
![MongoDB](https://img.shields.io/badge/MongoDB-Database-47A248?logo=mongodb)
![React](https://img.shields.io/badge/React-Frontend-61DAFB?logo=react)
![Docker](https://img.shields.io/badge/Docker-Containerization-2496ED?logo=docker)
![Kubernetes](https://img.shields.io/badge/Kubernetes-Orchestration-326CE5?logo=kubernetes)
![Prometheus](https://img.shields.io/badge/Prometheus-Monitoring-E6522C?logo=prometheus)
![Grafana](https://img.shields.io/badge/Grafana-Observability-F46800?logo=grafana)

---

## Overview

The Distributed Job Processing System is an event-driven platform designed to execute asynchronous workloads across multiple distributed workers.

The platform decouples job submission from execution using Apache Kafka, maintains persistent job states using MongoDB, and manages delayed execution and retry scheduling through Redis.

A centralized dashboard provides visibility into job execution, worker health, queue statistics, execution logs, and system performance.

The system is designed around scalability, reliability, fault tolerance, and observability.

---
#Live Link : https://scalable-distributed-task-orchestra.vercel.app/

<img width="959" height="511" alt="image" src="https://github.com/user-attachments/assets/857b6969-ded6-40e6-a15f-a48f34ae9be1" />


## Key Features

- **Asynchronous Job Processing** — Submit jobs without blocking the client.
- **Distributed Workers** — Execute workloads concurrently across multiple worker instances.
- **Event-Driven Architecture** — Kafka-based communication between producers and consumers.
- **Automatic Retries** — Exponential backoff for failed job execution.
- **Dead Letter Queue (DLQ)** — Isolate jobs that exhaust their execution attempts.
- **Idempotency** — Prevent duplicate job submissions using idempotency keys.
- **Optimistic Locking** — Reduce conflicting job updates across concurrent workers.
- **Delayed Job Scheduling** — Schedule jobs and retries using Redis.
- **Persistent Job State** — Store job metadata, execution results, and failure details in MongoDB.
- **Job Priority Metadata** — Categorize jobs by priority.
- **Execution Timeout** — Apply configurable time limits to job execution.
- **Worker Management** — Track worker availability and processing activity.
- **Monitoring Dashboard** — Inspect jobs, logs, queue statistics, and analytics.
- **Horizontal Scalability** — Kubernetes configurations for scalable deployments.
- **CI/CD Pipeline** — Automated testing and container build verification using GitHub Actions.

---

## System Architecture

```mermaid
flowchart TD
    U[Client / User] --> F[React Dashboard]
    F --> A[Spring Boot REST API]

    A --> M[(MongoDB)]
    A --> K[Apache Kafka]

    K --> W1[Worker Instance 1]
    K --> W2[Worker Instance 2]
    K --> W3[Worker Instance N]

    W1 --> M
    W2 --> M
    W3 --> M

    W1 --> R[(Redis Delayed Queue)]
    W2 --> R
    W3 --> R

    R --> S[Retry Scheduler]
    S --> K

    W1 --> D[Dead Letter Queue]
    W2 --> D
    W3 --> D

    A --> P[Prometheus]
    W1 --> P
    W2 --> P
    W3 --> P

    P --> G[Grafana Dashboard]
```

### Architecture Highlights

| Component | Responsibility |
|---|---|
| REST API | Job submission, validation, and lifecycle management |
| Apache Kafka | Distributed event streaming and job delivery |
| Worker Service | Concurrent execution of asynchronous workloads |
| MongoDB | Persistent job states, metadata, and results |
| Redis | Delayed execution and retry scheduling |
| Retry Scheduler | Redispatch failed and scheduled jobs |
| Dead Letter Queue | Isolation of permanently failed jobs |
| React Dashboard | Job management and system visibility |
| Prometheus | Application metrics collection |
| Grafana | Metrics visualization |
| Kubernetes | Container orchestration and horizontal scaling |

---

## Technology Stack

### Backend

| Technology | Purpose |
|---|---|
| Java 21 | Core programming language |
| Spring Boot | Backend application framework |
| Spring Data MongoDB | Database integration |
| Spring Kafka | Event-driven communication |
| Spring Data Redis | Redis integration |
| Maven | Dependency management and build automation |
| JUnit 5 | Unit testing |
| Mockito | Mock-based testing |

### Frontend

| Technology | Purpose |
|---|---|
| React | User interface |
| TypeScript | Type-safe frontend development |
| Vite | Frontend build tooling |
| Tailwind CSS | Responsive UI styling |
| TanStack Query | Server state management |
| Recharts | Data visualization |
| Vitest | Frontend testing |

### Infrastructure & DevOps

| Technology | Purpose |
|---|---|
| Docker | Application containerization |
| Docker Compose | Local multi-container orchestration |
| Kubernetes | Distributed deployment |
| Prometheus | Metrics collection |
| Grafana | Monitoring and visualization |
| GitHub Actions | Continuous integration |

---

## Job Processing Workflow

```mermaid
flowchart TD
    A[Submit Job] --> B[Validate Request]
    B --> C[Persist Job in MongoDB]
    C --> D[Publish Job to Kafka]
    D --> E[Worker Claims Job]
    E --> F[Execute Job]
    F --> G{Execution Successful?}

    G -->|Yes| H[COMPLETED]
    G -->|No| I{Attempts Remaining?}

    I -->|Yes| J[RETRYING]
    J --> K[Redis Delayed Queue]
    K --> D

    I -->|No| L[FAILED]
    L --> M[Dead Letter Queue]
```

1. A client submits a job through the REST API.
2. The API validates the request and persists the job in MongoDB.
3. The job identifier is published to Kafka.
4. An available worker claims the job.
5. The worker executes the assigned workload.
6. Successful jobs are marked as completed.
7. Failed jobs are scheduled for retry using exponential backoff.
8. Jobs that exhaust their execution attempts are moved to the Dead Letter Queue.
9. Execution statistics and logs are available through the dashboard.

---

## Job Lifecycle

| Status | Description |
|---|---|
| `QUEUED` | Job is waiting for execution |
| `RUNNING` | Job is being processed by a worker |
| `COMPLETED` | Job execution completed successfully |
| `RETRYING` | Job is waiting for another execution attempt |
| `FAILED` | Job exhausted its configured attempts |
| `CANCELLED` | Job was cancelled |

### Supported Job Types

- Email Processing
- Report Generation
- Data Processing
- Custom Jobs

### Job Priority Levels

- LOW
- NORMAL
- HIGH
- CRITICAL

---

## Reliability & Fault Tolerance

### Exponential Backoff

Failed jobs are retried using configurable exponential backoff to reduce unnecessary load on downstream services.

```text
Delay = Base Delay × Multiplier^(Attempt - 1)
```

Example with a base delay of 2 seconds and multiplier of 2:

| Retry | Delay |
|---|---|
| Retry 1 | 2 seconds |
| Retry 2 | 4 seconds |
| Retry 3 | 8 seconds |
| Retry 4 | 16 seconds |

Actual retry count depends on the job configuration.

### Idempotency

Clients can provide an idempotency key to prevent repeated submissions from creating duplicate jobs.

### Concurrency Control

MongoDB optimistic locking helps prevent multiple workers from successfully claiming the same job version.

### Durable Job State

Job metadata and execution states are persisted in MongoDB. Persisted dispatch information also supports recovery when message publication or retry scheduling encounters failures.

### Dead Letter Queue

Jobs that exhaust their configured execution attempts are routed to a dedicated Kafka topic for failure inspection and potential recovery.

---

## Screenshots

### 1. System Overview Dashboard

![System Dashboard](docs/screenshots/dashboard.png)

Centralized overview of job execution, success rates, processing statistics, and active workers.

### 2. Job Management

![Job Management](docs/screenshots/jobs.png)

Manage submitted jobs, inspect execution states, filter workloads, and retry failed jobs.

### 3. Job Submission

![Create Job](docs/screenshots/create-job.png)

Submit asynchronous workloads with configurable job types, priorities, payloads, and execution settings.

### 4. Job Execution Details

![Job Details](docs/screenshots/job-details.png)

Inspect job metadata, execution results, failure information, and processing logs.

### 5. Distributed Worker Monitoring

![Worker Monitoring](docs/screenshots/workers.png)

Monitor worker availability, processing activity, and execution statistics.

### 6. Queue Management

![Queue Management](docs/screenshots/queues.png)

Inspect queue depth, pending jobs, delayed execution, and failed workloads.

### 7. Performance Analytics

![Analytics Dashboard](docs/screenshots/analytics.png)

Visualize job processing trends, throughput, execution duration, and success rates.

### 8. Grafana Monitoring

![Grafana Monitoring](docs/screenshots/grafana.png)

Visualize application metrics and distributed system performance using Prometheus and Grafana.

---

## REST API Endpoints

### Job Management

| Method | Endpoint | Description |
|---|---|---|
| POST | `/api/v1/jobs` | Submit a new job |
| GET | `/api/v1/jobs` | Retrieve jobs |
| GET | `/api/v1/jobs/{id}` | Retrieve job details |
| GET | `/api/v1/jobs/{id}/logs` | Retrieve execution logs |
| POST | `/api/v1/jobs/{id}/retry` | Retry a failed job |
| POST | `/api/v1/jobs/{id}/cancel` | Cancel a job |
| GET | `/api/v1/jobs/stats` | Retrieve job statistics |

### System Management

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/v1/workers` | Retrieve worker information |
| GET | `/api/v1/queue/stats` | Retrieve queue statistics |
| GET | `/api/v1/analytics` | Retrieve system analytics |
| GET | `/api/v1/settings` | Retrieve system settings |
| PUT | `/api/v1/settings` | Update system settings |
| GET | `/api/v1/health` | Check system health |

### Example Job Submission

```bash
curl -X POST http://localhost:8080/api/v1/jobs \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: report-001" \
  -d '{
    "name": "Generate Monthly Report",
    "type": "REPORT",
    "priority": "HIGH",
    "maxRetries": 3,
    "timeoutSeconds": 60,
    "payload": {
      "reportName": "Monthly Analytics",
      "format": "CSV"
    }
  }'
```

---

## Project Structure

```text
Scalable-Distributed-Task-Orchestration-Platform/
│
├── .github/
│   └── workflows/
│       └── ci.yml
│
├── backend/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/
│   │   │   │   └── com/jobprocessing/
│   │   │   │       ├── config/
│   │   │   │       ├── controller/
│   │   │   │       ├── dto/
│   │   │   │       ├── exception/
│   │   │   │       ├── model/
│   │   │   │       ├── repository/
│   │   │   │       ├── service/
│   │   │   │       └── worker/
│   │   │   └── resources/
│   │   └── test/
│   ├── Dockerfile
│   └── pom.xml
│
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── services/
│   │   ├── types/
│   │   └── __tests__/
│   ├── Dockerfile
│   └── package.json
│
├── infrastructure/
│   └── kubernetes/
│
├── docs/
│   └── screenshots/
│
├── scripts/
├── .env.example
├── .gitignore
├── docker-compose.yml
└── README.md
```

---

## Getting Started

### Prerequisites

Ensure the following tools are installed:

- Java 21+
- Maven 3.9+
- Node.js 20+
- npm
- Docker
- Docker Compose
- Git

### 1. Clone the Repository

```bash
git clone https://github.com/rishi02soni/Scalable-Distributed-Task-Orchestration-Platform.git

cd Scalable-Distributed-Task-Orchestration-Platform
```

### 2. Configure Environment Variables

```bash
cp .env.example .env
```

Update the environment configuration according to your local infrastructure.

### 3. Start the Application

```bash
docker compose up -d --build
```

### 4. Verify Running Containers

```bash
docker compose ps
```

### 5. View Application Logs

```bash
docker compose logs -f
```

### 6. Stop the Application

```bash
docker compose down
```

---

## Local Development

Ensure Kafka, MongoDB, and Redis are running before starting the backend.

### Backend

```bash
cd backend

mvn clean install

mvn spring-boot:run
```

### Frontend

```bash
cd frontend

npm ci

npm run dev
```

The Vite development server typically runs at:

```text
http://localhost:5173
```

---

## Testing

### Backend Unit Tests

```bash
cd backend
mvn clean test
```

### Frontend Tests

```bash
cd frontend
npm run test
```

### Production Builds

```bash
# Backend
cd backend
mvn clean package
```

```bash
# Frontend
cd frontend
npm run build
```

### Test Coverage Areas

- Job submission and validation
- Idempotent job creation
- Worker execution
- Duplicate message handling
- Optimistic locking
- Exponential backoff
- Retry exhaustion
- Dead Letter Queue routing
- REST API responses
- Frontend component rendering

---

## Kubernetes Deployment

The repository includes Kubernetes configurations under:

```text
infrastructure/kubernetes/
```

Configure the required secrets, container images, and infrastructure dependencies before deploying.

```bash
kubectl apply -f infrastructure/kubernetes/
```

Inspect deployment status:

```bash
kubectl get pods -n job-processing

kubectl get services -n job-processing

kubectl get deployments -n job-processing
```

The deployment architecture is designed to support independent worker scaling and container orchestration.

---

## Monitoring & Observability

The platform integrates Prometheus and Grafana to provide visibility into application performance.

### Key Metrics

- Job processing throughput
- Job execution duration
- End-to-end processing latency
- Successful and failed jobs
- Retry frequency
- Active worker count
- Queue depth
- Delayed jobs

These metrics help identify processing bottlenecks, workload patterns, and infrastructure issues.

---

## Performance Engineering

The architecture incorporates several techniques to improve scalability and processing efficiency.

| Optimization | Expected Benefit |
|---|---|
| Kafka partitioning | Parallel job consumption |
| Concurrent workers | Higher processing throughput |
| Asynchronous processing | Reduced client blocking |
| Redis scheduling | Efficient delayed execution |
| Exponential backoff | Reduced retry pressure |
| MongoDB indexing | Efficient job queries |
| Optimistic locking | Improved concurrency safety |
| Horizontal scaling | Increased processing capacity |

Performance improvements should be validated using reproducible load tests, documented baseline configurations, and measured throughput and latency.

---

## CI/CD Pipeline

GitHub Actions provides automated validation for repository changes.

```mermaid
flowchart LR
    A[Git Push / Pull Request] --> B[GitHub Actions]
    B --> C[Backend Tests and Build]
    B --> D[Frontend Tests and Build]
    C --> E[Docker Container Builds]
    D --> E
    E --> F[Build Verification]
```

The pipeline is designed to validate application code, execute automated tests, and verify container builds before deployment.

---

## Engineering Concepts Demonstrated

- Distributed Systems
- Event-Driven Architecture
- Asynchronous Processing
- Producer-Consumer Pattern
- Concurrent Programming
- Message Queues
- Idempotency
- Optimistic Locking
- Fault Tolerance
- Exponential Backoff
- Dead Letter Queues
- Horizontal Scaling
- Container Orchestration
- System Observability
- REST API Design
- Continuous Integration

---

## Future Enhancements

- JWT-based authentication and role-based access control
- Priority-aware job dispatching
- Distributed tracing using OpenTelemetry
- Kafka consumer lag monitoring
- Worker autoscaling based on queue metrics
- Workflow dependencies and DAG-based orchestration
- WebSocket-based live dashboard updates
- Multi-tenant job isolation
- Distributed load testing and performance benchmarking

---

## Author

**Rishi Soni**

Software Developer | Backend Engineering | Distributed Systems

[![GitHub](https://img.shields.io/badge/GitHub-rishi02soni-black?logo=github)](https://github.com/rishi02soni)

---

If you find this project useful, consider giving the repository a star.
