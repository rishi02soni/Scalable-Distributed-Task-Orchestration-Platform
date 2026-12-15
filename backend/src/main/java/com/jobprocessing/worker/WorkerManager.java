package com.jobprocessing.worker;

import com.jobprocessing.model.*;
import com.jobprocessing.repository.JobRepository;
import com.jobprocessing.service.JobLogService;
import com.jobprocessing.service.QueueService;
import com.jobprocessing.service.SettingsService;
import com.jobprocessing.service.WorkerService;
import com.jobprocessing.worker.executor.JobExecutor;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.dao.OptimisticLockingFailureException;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.InetAddress;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class WorkerManager {

    private static final Logger log = LoggerFactory.getLogger(WorkerManager.class);

    private final JobRepository jobRepository;
    private final QueueService queueService;
    private final JobLogService logService;
    private final WorkerService workerService;
    private final SettingsService settingsService;
    private final MeterRegistry metrics;
    private final Map<JobType, JobExecutor> executorMap = new EnumMap<>(JobType.class);

    @Value("${app.worker.enabled:true}")
    private boolean workerEnabled;

    @Value("${app.worker.concurrency:4}")
    private int concurrency;

    private String workerId;
    private String hostname;
    private ExecutorService threadPool;
    private final AtomicInteger activeJobs = new AtomicInteger(0);
    private final AtomicLong completedCount = new AtomicLong(0);
    private final AtomicLong failedCount = new AtomicLong(0);

    public WorkerManager(
            JobRepository jobRepository,
            QueueService queueService,
            JobLogService logService,
            WorkerService workerService,
            SettingsService settingsService,
            MeterRegistry metrics,
            List<JobExecutor> executors
    ) {
        this.jobRepository = jobRepository;
        this.queueService = queueService;
        this.logService = logService;
        this.workerService = workerService;
        this.settingsService = settingsService;
        this.metrics = metrics;

        for (JobExecutor executor : executors) {
            this.executorMap.put(executor.getSupportedType(), executor);
        }
    }

    @PostConstruct
    public void start() {
        if (!workerEnabled) {
            log.info("Worker processing is disabled on this instance (WORKER_ENABLED=false)");
            return;
        }

        try {
            this.hostname = InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            this.hostname = "localhost";
        }
        this.workerId = "worker-" + hostname + "-" + UUID.randomUUID().toString().substring(0, 6);
        this.threadPool = Executors.newFixedThreadPool(concurrency);
        workerService.registerWorker(workerId, hostname, concurrency);
    }

    @KafkaListener(topics = "${app.queue.stream-name}", groupId = "${app.queue.group-name}",
            concurrency = "${app.worker.concurrency}", autoStartup = "${app.worker.enabled}")
    public void processRecord(String jobId) {
        Job job = jobRepository.findById(jobId).orElse(null);
        if (job == null || job.getStatus() != JobStatus.QUEUED ||
                (job.getDispatchAt() != null && job.getDispatchAt().isAfter(Instant.now()))) return;

        activeJobs.incrementAndGet();
        try {
            int attempt = job.getAttemptCount() + 1;
            job.setStatus(JobStatus.RUNNING);
            job.setAttemptCount(attempt);
            job.setWorkerId(workerId);
            job.setStartedAt(Instant.now());
            job.setUpdatedAt(Instant.now());
            try {
                jobRepository.save(job);
            } catch (OptimisticLockingFailureException claimedElsewhere) {
                return;
            }

            logService.logInfo(jobId, String.format(
                    "Picked up by worker [%s] on attempt %d/%d",
                    workerId, attempt, job.getMaxRetries()
            ));

            JobExecutor executor = executorMap.get(job.getType());
            if (executor == null) {
                throw new IllegalStateException("No registered executor for job type: " + job.getType());
            }

            // Execute with watchdog timeout
            int timeoutSec = job.getTimeoutSeconds() > 0 ? job.getTimeoutSeconds() : 60;
            Future<Map<String, Object>> future = threadPool.submit(() -> executor.execute(job, logService));
            Map<String, Object> result;
            try {
                result = future.get(timeoutSec, TimeUnit.SECONDS);
            } catch (Exception failure) {
                future.cancel(true);
                handleJobFailure(job, failure);
                return;
            }

            Instant completedAt = Instant.now();
            long duration = Duration.between(job.getStartedAt(), completedAt).toMillis();

            job.setStatus(JobStatus.COMPLETED);
            job.setResult(result);
            job.setCompletedAt(completedAt);
            job.setDurationMs(duration);
            job.setErrorDetails(null);
            job.setUpdatedAt(Instant.now());
            jobRepository.save(job);

            metrics.counter("job.processing.completed").increment();
            metrics.timer("job.processing.duration").record(duration, TimeUnit.MILLISECONDS);
            metrics.timer("job.processing.end.to.end").record(Duration.between(job.getCreatedAt(), completedAt));
            completedCount.incrementAndGet();

            logService.logInfo(jobId, String.format("Job COMPLETED successfully in %d ms", duration));

        } finally {
            activeJobs.decrementAndGet();
        }
    }

    private void handleJobFailure(Job job, Exception exception) {
        String jobId = job.getId();
        Throwable cause = exception;
        if (exception instanceof ExecutionException && exception.getCause() != null) {
            cause = exception.getCause();
        } else if (exception instanceof TimeoutException) {
            cause = new TimeoutException("Job execution exceeded maximum timeout limit");
        }

        StringWriter sw = new StringWriter();
        cause.printStackTrace(new PrintWriter(sw));

        ErrorDetails error = new ErrorDetails(
                cause.getMessage() != null ? cause.getMessage() : cause.getClass().getSimpleName(),
                cause.getClass().getSimpleName(),
                sw.toString(),
                Instant.now()
        );

        failedCount.incrementAndGet();

        job.setErrorDetails(error);
        job.setUpdatedAt(Instant.now());

        if (job.getAttemptCount() < job.getMaxRetries()) {
            // RETRY WITH EXPONENTIAL BACKOFF
            long baseBackoff = settingsService.getLongSetting("backoffBaseMs", 2000L);
            double multiplier = settingsService.getDoubleSetting("backoffMultiplier", 2.0);
            long delayMs = (long) (baseBackoff * Math.pow(multiplier, Math.max(0, job.getAttemptCount() - 1)));

            job.setStatus(JobStatus.RETRYING);
            job.setDispatchAt(Instant.now().plusMillis(delayMs));
            metrics.counter("job.processing.retries").increment();
            jobRepository.save(job);

            queueService.scheduleRetry(job, delayMs);

            logService.logWarn(jobId, String.format(
                    "Attempt %d/%d failed: %s. Re-scheduling retry in %d ms",
                    job.getAttemptCount(), job.getMaxRetries(), cause.getMessage(), delayMs
            ));
        } else {
            // RETRIES EXHAUSTED -> DEAD LETTER QUEUE (DLQ)
            Instant completedAt = Instant.now();
            job.setStatus(JobStatus.FAILED);
            job.setCompletedAt(completedAt);
            if (job.getStartedAt() != null) {
                job.setDurationMs(Duration.between(job.getStartedAt(), completedAt).toMillis());
            }
            jobRepository.save(job);

            metrics.counter("job.processing.failed").increment();
            queueService.moveToDlq(job, cause.getMessage());

            logService.logError(jobId, String.format(
                    "Job exhausted all %d retry attempts. Final status FAILED. Moved to DLQ.",
                    job.getMaxRetries()
            ), Map.of("errorType", cause.getClass().getSimpleName(), "message", cause.getMessage() != null ? cause.getMessage() : ""));
        }
    }

    @PreDestroy
    public void stop() {
        if (threadPool != null) {
            threadPool.shutdown();
            try {
                if (!threadPool.awaitTermination(5, TimeUnit.SECONDS)) {
                    threadPool.shutdownNow();
                }
            } catch (InterruptedException e) {
                threadPool.shutdownNow();
            }
        }
        if (workerId != null) {
            workerService.markWorkerDead(workerId);
        }
        log.info("WorkerManager stopped: {}", workerId);
    }

    public String getWorkerId() {
        return workerId;
    }

    public int getActiveJobs() {
        return activeJobs.get();
    }

    public long getCompletedCount() {
        return completedCount.get();
    }

    public long getFailedCount() {
        return failedCount.get();
    }
}
