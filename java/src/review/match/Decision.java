package review.match;

import review.model.Candidate;
import review.model.Job;
import review.model.Reason;
import review.model.Review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns the scores for one review into one outcome: matched (high or medium), needs review (low), or no match.
 * It never guesses: a review with thin or tied evidence gets "needs review" or "no match", not a forced pick.
 * Same thresholds and rules as python/decision.py.
 */
public final class Decision {
    // Limit: these thresholds were chosen after seeing the scores of the 40 sample reviews, so the split looks good
    // by construction. Upgrade path: tune them from reviewer corrections.
    /** A top score below this is too thin to name a job: no match. */
    static final int NO_MATCH_FLOOR = 40;
    /** If the top two are within this many points of each other, the review needs a person: needs review. */
    static final int REVIEW_MARGIN = 10;
    /** High confidence needs at least this top score ... */
    static final int HIGH_SCORE = 60;
    /** ... and at least this margin over the runner-up. Below either one, the match is medium. */
    static final int HIGH_MARGIN = 30;
    static final String NO_CANDIDATE_REASON = "no job matches the author's name, email or a named relative";

    /**
     * The outcome for one review.
     * @param outcome "matched", "needs review" or "no match"
     * @param confidence "high", "medium", "low" or "none"
     * @param jobId the matched job, or null unless the outcome is "matched"
     * @param runnerUp the second-best job, or null if there was only one candidate
     * @param reasons why this outcome, then the top candidate's signals (and the runner-up's, for "needs review")
     */
    public record Result(String outcome, String confidence, String jobId, String runnerUp, List<String> reasons) {}

    private Decision() {}

    /**
     * Decides one review. The rules run in this order and the first one that fires wins:
     * <ol>
     *   <li>Junk (test, placeholder, future-dated, or a service we don't offer): no match.</li>
     *   <li>No candidates at all: no match.</li>
     *   <li>Top score under {@link #NO_MATCH_FLOOR}: no match.</li>
     *   <li>Top two within {@link #REVIEW_MARGIN}: needs review (low).</li>
     *   <li>Otherwise matched. It is high only if no cause below applies; each cause that applies makes it medium.</li>
     * </ol>
     */
    public static Result decide(Review review, List<Job> jobs, Instant now) {
        // 1. Junk: decided before any scoring.
        String junk = Filters.junkReason(review, now);
        if (junk != null) return result("no match", "none", List.of(junk), List.of(), null);

        // 2. Nothing scored: no job has an identity signal, so there is nothing to match.
        List<Candidate> cands = Scoring.scoreCandidates(review, jobs);
        if (cands.isEmpty()) return result("no match", "none", List.of(NO_CANDIDATE_REASON), cands, null);

        Candidate top = cands.get(0);
        Candidate second = cands.size() > 1 ? cands.get(1) : null;
        Integer margin = second == null ? null : top.score() - second.score();

        // 3. The best candidate is too weak to name.
        if (top.score() < NO_MATCH_FLOOR) {
            return result("no match", "none", List.of("best candidate " + top.jobId() + " scores " + top.score()
                    + ", below the floor of " + NO_MATCH_FLOOR), cands, top);
        }
        // 4. Two candidates too close to call. Show both and let a person decide.
        if (second != null && margin <= REVIEW_MARGIN) {
            return result("needs review", "low", List.of("top two candidates are within " + REVIEW_MARGIN
                    + " points: " + top.jobId() + " " + top.score() + ", " + second.jobId() + " " + second.score()),
                    cands, top);
        }

        // 5. Matched. Collect the causes that keep it from high; each one listed here makes it medium.
        Reason identity = identityOf(top);
        List<String> causes = new ArrayList<>();
        // 5a. The name is only partial, or the match came from an email or a relative.
        if (!(identity.text().startsWith("name exact") || identity.text().startsWith("name close"))) {
            causes.add("identity is not an exact or close name match (" + identity.text() + ")");
        }
        // 5b. Another job has a stronger identity signal (the review may really be about that one).
        for (Candidate c : cands.subList(1, cands.size())) {
            if (identityOf(c).points() > identity.points()) {
                causes.add("a runner-up has a stronger identity match");
                break;
            }
        }
        // 5c. A signal on the top candidate argues against it: a negative point signal, or a click after the review.
        for (Reason r : top.reasons()) {
            if (r.points() < 0 || r.text().equals(Scoring.CLICK_AFTER_REVIEW)) {
                causes.add("a signal contradicts the match (" + r.text() + ")");
                break;
            }
        }
        // 5d. The customer did click the link, but so long ago (more than 7 days) that the click earned nothing.
        // The job's click time is checked directly, because the click signal is only added when it was recent enough.
        Instant topClick = jobs.stream().filter(j -> j.jobId().equals(top.jobId())).findFirst().orElseThrow().clickedAt();
        boolean hasClickReason = top.reasons().stream().anyMatch(r -> r.signal().equals("click"));
        if (topClick != null && !hasClickReason) {
            causes.add("link clicked more than 7 days before the review, too old to count");
        }
        // 5e. The score or the margin is below the bar for high.
        if (top.score() < HIGH_SCORE) causes.add("score " + top.score() + " is under " + HIGH_SCORE);
        if (second != null && margin < HIGH_MARGIN) causes.add("margin " + margin + " is under " + HIGH_MARGIN);

        // 6. Any cause makes it medium; no cause makes it high.
        if (!causes.isEmpty()) return result("matched", "medium", causes, cands, top);
        String clear = "clear winner, score " + top.score() + (second == null ? "" : ", margin " + margin);
        return result("matched", "high", List.of(clear), cands, top);
    }

    /** The identity signal of a candidate. Every candidate has one: Scoring only keeps candidates that have it. */
    private static Reason identityOf(Candidate c) {
        for (Reason r : c.reasons()) {
            if (r.signal().equals("identity")) return r;
        }
        throw new IllegalStateException("candidate without an identity signal: " + c.jobId());
    }

    /**
     * Builds the Result. The reasons are, in order: why this outcome, then every signal of the top candidate, and
     * for "needs review" also every signal of the runner-up, so a reviewer sees what it was weighed against.
     * Only "matched" sets jobId; a review that needs review or has no match leaves it null.
     */
    private static Result result(String outcome, String confidence, List<String> reasons, List<Candidate> cands,
                                 Candidate top) {
        boolean matched = outcome.equals("matched");
        boolean showRunnerUp = outcome.equals("needs review");
        String jobId = matched ? top.jobId() : null;
        List<String> all = new ArrayList<>(reasons);
        if (top != null) {
            for (Reason r : top.reasons()) all.add(r.signal() + ": " + r.text() + " (" + signed(r.points()) + ")");
        }
        if (showRunnerUp) {
            Candidate runner = cands.get(1);
            for (Reason r : runner.reasons()) {
                all.add("runner-up " + runner.jobId() + ": " + r.signal() + ": " + r.text() + " (" + signed(r.points()) + ")");
            }
        }
        String runnerUp = cands.size() > 1 ? cands.get(1).jobId() : null;
        return new Result(outcome, confidence, jobId, runnerUp, all);
    }

    /** Formats points with an explicit sign, as Python's "%+d" does: +40, -30, or +0. */
    private static String signed(int points) {
        return String.format("%+d", points);
    }
}
