package review.io;

import review.model.Job;
import review.model.Review;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Loads jobs.csv and reviews.csv from the data folder into typed records. */
public final class Loader {
    private Loader() {}

    public static List<Job> loadJobs(Path dataDir) throws IOException {
        List<Job> jobs = new ArrayList<>();
        for (Map<String, String> r : CsvUtil.readCsv(dataDir.resolve("jobs.csv"))) {
            jobs.add(new Job(r.get("job_id"), r.get("customer_name"), r.get("customer_phone"), r.get("customer_email"),
                    r.get("service_type"), r.get("crew_member"), Timestamps.parse(r.get("job_started_at")),
                    Timestamps.parse(r.get("review_requested_at")), Timestamps.parse(r.get("review_link_clicked_at"))));
        }
        return jobs;
    }

    public static List<Review> loadReviews(Path dataDir) throws IOException {
        List<Review> reviews = new ArrayList<>();
        for (Map<String, String> r : CsvUtil.readCsv(dataDir.resolve("reviews.csv"))) {
            reviews.add(new Review(r.get("review_id"), r.get("author_name"), Timestamps.parse(r.get("posted_at")),
                    r.getOrDefault("review_text", "")));
        }
        return reviews;
    }
}
