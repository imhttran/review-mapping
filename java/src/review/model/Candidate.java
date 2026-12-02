package review.model;

import java.util.List;

/** A job a review could be about, with its total score and the signals behind it. */
public record Candidate(String jobId, int score, List<Reason> reasons) {}
