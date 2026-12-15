package com.jobprocessing.worker;

import com.jobprocessing.model.*;
import com.jobprocessing.repository.JobRepository;
import com.jobprocessing.service.*;
import com.jobprocessing.worker.executor.JobExecutor;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.*;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.util.ReflectionTestUtils;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KafkaWorkerTest {
    private final JobRepository jobs = mock(JobRepository.class);
    private final QueueService queue = mock(QueueService.class);
    private final JobExecutor executor = mock(JobExecutor.class);
    private final SettingsService settings = mock(SettingsService.class);
    private final JobLogService logs = mock(JobLogService.class);
    private final Job job = new Job();
    private WorkerManager worker;

    @BeforeEach
    void start() {
        job.setId("test");
        job.setStatus(JobStatus.QUEUED);
        job.setType(JobType.CUSTOM);
        when(jobs.findById("test")).thenReturn(Optional.of(job));
        when(executor.getSupportedType()).thenReturn(JobType.CUSTOM);
        worker = new WorkerManager(jobs, queue, logs, mock(WorkerService.class), settings,
                new SimpleMeterRegistry(), List.of(executor));
        ReflectionTestUtils.setField(worker, "workerEnabled", true);
        ReflectionTestUtils.setField(worker, "concurrency", 1);
        worker.start();
    }

    @AfterEach
    void stop() {
        worker.stop();
    }

    @Test
    void duplicateDeliveryAfterSuccessDoesNotRunAgain() throws Exception {
        worker.processRecord("test");
        worker.processRecord("test");
        verify(executor, times(1)).execute(job, logs);
        assertEquals(JobStatus.COMPLETED, job.getStatus());
        assertNull(job.getDispatchAt());
    }

    @Test
    void lostClaimDoesNotExecuteOrScheduleFailure() throws Exception {
        when(jobs.save(job)).thenThrow(new OptimisticLockingFailureException("lost race"));
        worker.processRecord("test");
        verify(executor, never()).execute(any(), any());
        verifyNoInteractions(queue);
    }

    @Test
    void staleMessageCannotBypassDelay() {
        job.setDispatchAt(Instant.now().plusSeconds(60));
        worker.processRecord("test");
        verify(jobs, never()).save(any());
    }

    @Test
    void failureBacksOffThenExhaustsAttempts() throws Exception {
        when(executor.execute(job, logs)).thenThrow(new IllegalArgumentException("failure"));
        when(settings.getLongSetting("backoffBaseMs", 2000L)).thenReturn(2000L);
        when(settings.getDoubleSetting("backoffMultiplier", 2.0)).thenReturn(2.0);
        job.setMaxRetries(2);
        worker.processRecord("test");
        assertEquals(JobStatus.RETRYING, job.getStatus());
        assertTrue(job.getDispatchAt().isAfter(Instant.now()));
        verify(queue).scheduleRetry(job, 2000L);
        worker.processRecord("test");
        assertEquals(1, job.getAttemptCount());
        job.setStatus(JobStatus.QUEUED);
        worker.processRecord("test");
        assertEquals(JobStatus.FAILED, job.getStatus());
        assertNotNull(job.getDispatchAt());
        verify(queue).moveToDlq(job, "failure");
    }
}
