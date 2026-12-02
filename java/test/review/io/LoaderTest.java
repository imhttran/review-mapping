package review.io;

import review.Check;
import review.model.Job;
import review.model.Review;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static review.Check.check;

/** Tests for Loader: jobs.csv and reviews.csv become typed records, blanks become null, a missing column is empty. */
public final class LoaderTest {
    private LoaderTest() {}

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("loader-check");
        Files.writeString(dir.resolve("jobs.csv"),
                "job_id,customer_name,customer_phone,customer_email,service_type,crew_member,"
                        + "job_started_at,review_requested_at,review_link_clicked_at\n"
                        + "J1,Sarah Johnson,555-0101,s@example.com,Deep clean,Ana,2026-05-28,,2026-05-29T10:00:00Z\n");
        // No review_text column at all: the text must default to empty.
        Files.writeString(dir.resolve("reviews.csv"),
                "review_id,author_name,posted_at\nR1,Sarah Johnson,2026-06-01\nR2,Zed Quux,\n");

        List<Job> jobs = Loader.loadJobs(dir);
        check(jobs.size() == 1, "one job row loads");
        Job job = jobs.get(0);
        check(job.jobId().equals("J1") && job.customerName().equals("Sarah Johnson")
                        && job.customerPhone().equals("555-0101") && job.serviceType().equals("Deep clean")
                        && job.crew().equals("Ana"), "text columns map to the right fields");
        check(job.startedAt().equals(Instant.parse("2026-05-28T00:00:00Z")), "job_started_at date becomes midnight UTC");
        check(job.requestedAt() == null, "blank review_requested_at becomes null");
        check(job.clickedAt().equals(Instant.parse("2026-05-29T10:00:00Z")), "UTC datetime is parsed");

        List<Review> reviews = Loader.loadReviews(dir);
        check(reviews.size() == 2, "two review rows load");
        check(reviews.get(0).reviewId().equals("R1") && reviews.get(0).author().equals("Sarah Johnson"),
                "review columns map to the right fields");
        check(reviews.get(0).text().isEmpty(), "missing review_text column defaults to empty");
        check(reviews.get(1).postedAt() == null, "blank posted_at becomes null");
        Check.finish();
    }
}
