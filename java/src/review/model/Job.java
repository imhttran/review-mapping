package review.model;

import java.time.Instant;

/** One row of jobs.csv. Blank fields are null. */
public record Job(String jobId, String customerName, String customerPhone, String customerEmail,
           String serviceType, String crew, Instant startedAt, Instant requestedAt, Instant clickedAt) {}
