package review.model;

import java.time.Instant;

/** One row of reviews.csv. Blank posted_at is null. */
public record Review(String reviewId, String author, Instant postedAt, String text) {}
