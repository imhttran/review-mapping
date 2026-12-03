package review.report;

import review.match.Decision;
import review.model.Job;
import review.model.Review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Turns each review's decision into one output row, with the customer key and the shared-job note. */
public final class ResultRows {
    private ResultRows() {}

    /** One row of results.csv. primaryReason is the first reason, which no_match.csv repeats. */
    public record Row(String reviewId, String authorName, String outcome, String confidence, String jobId,
                      String customerId, String customerName, String runnerUp, String reasons, String primaryReason) {}

    /** The customer key is the job's phone number. Blank -> "" (none in the sample). */
    static String customerId(Job job) {
        return job == null || job.customerPhone() == null ? "" : job.customerPhone().strip();
    }

    /**
     * One row per review, in input order. Shared jobs are flagged on every row that claims them, not
     * downgraded: one job can have reviews from several sites or from several people in a household
     * (PRD R8). Only matched rows have a job ID, so needs-review rows are skipped.
     */
    public static List<Row> build(List<Review> reviews, List<Job> jobs, Instant now) {
        Map<String, Job> jobsById = new HashMap<>();
        for (Job j : jobs) jobsById.put(j.jobId(), j);
        List<Decision.Result> decisions = new ArrayList<>();
        Map<String, List<String>> byJob = new HashMap<>();
        for (Review review : reviews) {
            Decision.Result d = Decision.decide(review, jobs, now);
            decisions.add(d);
            if (d.jobId() != null) byJob.computeIfAbsent(d.jobId(), k -> new ArrayList<>()).add(review.reviewId());
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < reviews.size(); i++) {
            Review review = reviews.get(i);
            Decision.Result d = decisions.get(i);
            Job job = d.jobId() == null ? null : jobsById.get(d.jobId());
            List<String> others = new ArrayList<>();
            for (String id : byJob.getOrDefault(d.jobId(), List.of())) {
                if (!id.equals(review.reviewId())) others.add(id);
            }
            String reasons = String.join(" | ", d.reasons());
            if (!others.isEmpty()) reasons += " | shared job: also matched by " + String.join(", ", others);
            rows.add(new Row(review.reviewId(), review.author(), d.outcome(), d.confidence(),
                    d.jobId() == null ? "" : d.jobId(), customerId(job), job == null ? "" : job.customerName(),
                    d.runnerUp() == null ? "" : d.runnerUp(), reasons, d.reasons().get(0)));
        }
        return rows;
    }
}
