package review.report;

import review.Check;
import review.model.Job;
import review.model.Review;
import review.report.ResultRows.Row;

import java.time.Instant;
import java.util.List;

import static review.Check.check;

/** Tests for ResultRows: matched and no-match rows, the customer key, and the shared-job note. */
public final class ResultRowsTest {
    private ResultRowsTest() {}

    public static void main(String[] args) {
        Job job = new Job("J1", "Sarah Johnson", " 555-0101 ", "s@example.com", "Deep clean", "Ana",
                Instant.parse("2026-05-28T00:00:00Z"), null, Instant.parse("2026-05-29T10:00:00Z"));
        List<Review> reviews = List.of(
                new Review("R1", "Sarah Johnson", Instant.parse("2026-06-01T00:00:00Z"), "great"),
                new Review("R2", "Zed Quux", Instant.parse("2026-06-01T00:00:00Z"), "meh"),
                new Review("R3", "Sarah Johnson", Instant.parse("2026-06-02T00:00:00Z"), "nice"));
        List<Row> rows = ResultRows.build(reviews, List.of(job), Instant.parse("2026-06-10T00:00:00Z"));

        check(rows.size() == 3 && rows.get(0).reviewId().equals("R1") && rows.get(2).reviewId().equals("R3"),
                "one row per review, in input order");

        Row matched = rows.get(0);
        check(matched.outcome().equals("matched") && matched.jobId().equals("J1"), "R1 matches J1");
        check(matched.customerId().equals("555-0101"), "customer_id is the stripped phone");
        check(matched.customerName().equals("Sarah Johnson"), "customer_name comes from the job");

        Row none = rows.get(1);
        check(none.outcome().equals("no match") && none.jobId().isEmpty() && none.customerId().isEmpty()
                        && none.customerName().isEmpty(), "unmatched review has blank job and customer fields");
        check(!none.reasons().isEmpty() && none.primaryReason().equals(none.reasons().split(" \\| ")[0]),
                "primary reason is the first reason");

        check(matched.reasons().contains("shared job: also matched by R3"),
                "R1 notes that R3 also claims J1 (got: " + matched.reasons() + ")");
        check(!rows.get(0).reasons().contains("shared job: also matched by R1") && rows.get(2).reasons().contains("R1"),
                "R3 notes R1 as the other claimant");
        Check.finish();
    }
}
