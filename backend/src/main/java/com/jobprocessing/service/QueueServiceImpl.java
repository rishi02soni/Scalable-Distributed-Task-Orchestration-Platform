package com.jobprocessing.service;

import com.jobprocessing.dto.QueueStatsResponse;
import com.jobprocessing.model.*;
import com.jobprocessing.repository.JobRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.TimeUnit;

@Service
public class QueueServiceImpl implements QueueService {
    private static final Logger log = LoggerFactory.getLogger(QueueServiceImpl.class);
    private final KafkaTemplate<String,String> kafka;
    private final StringRedisTemplate redis;
    private final MongoTemplate mongo;
    private final JobRepository jobs;
    private final ObjectMapper json;
    @Value("${app.queue.stream-name}") private String topic;
    @Value("${app.queue.group-name}") private String group;
    @Value("${app.queue.dlq-stream-name}") private String dlq;
    @Value("${app.queue.delayed-zset-name}") private String delayed;

    public QueueServiceImpl(KafkaTemplate<String,String> kafka, StringRedisTemplate redis,
                            MongoTemplate mongo, JobRepository jobs, ObjectMapper json) {
        this.kafka = kafka;
        this.redis = redis;
        this.mongo = mongo;
        this.jobs = jobs;
        this.json = json;
    }

    public String publishJob(Job job) {
        return send(job, topic, job.getId());
    }

    private String send(Job job, String destination, String message) {
        try {
            var metadata = kafka.send(destination, job.getId(), message)
                    .get(15, TimeUnit.SECONDS).getRecordMetadata();
            // Clear only this dispatch. A newer attempt may already have scheduled a retry.
            mongo.updateFirst(Query.query(Criteria.where("_id").is(job.getId())
                    .and("version").is(job.getVersion())),
                    new Update().unset("dispatchAt").set("version", job.getVersion()), Job.class);
            return metadata.partition() + ":" + metadata.offset();
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Dispatch pending for " + job.getId(), e);
        }
    }

    public void moveToDlq(Job job, String reason) {
        try {
            send(job, dlq, json.writeValueAsString(Map.of("jobId", job.getId(),
                    "attempts", job.getAttemptCount(), "reason", Objects.toString(reason, "Failed"),
                    "version", job.getVersion())));
        } catch (Exception e) {
            log.error("DLQ dispatch pending for {}", job.getId(), e);
        }
    }

    public void scheduleRetry(Job job, long delayMs) {
        try {
            redis.opsForZSet().add(delayed, job.getId(), job.getDispatchAt().toEpochMilli());
        } catch (RuntimeException e) {
            log.warn("Using MongoDB delay fallback for {}", job.getId(), e);
        }
    }

    public Set<String> pollDueDelayedJobs() {
        Set<String> ids = new LinkedHashSet<>();
        try {
            var due = redis.opsForZSet().rangeByScore(delayed, 0, System.currentTimeMillis(), 0, 100);
            if (due != null) for (String id : due) {
                if (Long.valueOf(1).equals(redis.opsForZSet().remove(delayed, id))) ids.add(id);
            }
        } catch (RuntimeException e) {
            log.warn("Redis unavailable, checking persisted dispatches", e);
        }
        jobs.findTop100ByDispatchAtBeforeOrderByDispatchAtAsc(Instant.now().minusSeconds(15))
                .forEach(job -> ids.add(job.getId()));
        return ids;
    }

    public QueueStatsResponse getQueueStats() {
        var stats = new QueueStatsResponse();
        stats.setStreamName(topic);
        stats.setQueueDepth(jobs.countByStatus(JobStatus.QUEUED));
        stats.setPendingMessages(jobs.countByStatus(JobStatus.RUNNING));
        stats.setDlqSize(jobs.countByStatus(JobStatus.FAILED));
        stats.setDelayedQueueSize(Optional.ofNullable(redis.opsForZSet().zCard(delayed)).orElse(0L));
        long rate = jobs.countByStatusAndCompletedAtAfter(JobStatus.COMPLETED, Instant.now().minusSeconds(60));
        stats.setThroughputPerMinute(rate);
        stats.setEstimatedLatencySeconds(rate == 0 ? 0 : stats.getQueueDepth() * 60.0 / rate);
        stats.setConsumerGroups(List.of());
        stats.setRecentPending(List.of());
        return stats;
    }

    public String getStreamName() { return topic; }
    public String getGroupName() { return group; }
    public String getDlqStreamName() { return dlq; }
    public String getDelayedZSetName() { return delayed; }
}
