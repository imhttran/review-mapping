package review.match;

import review.model.Candidate;
import review.model.Job;
import review.model.Reason;
import review.model.Review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** One outcome per review (matched high or medium, needs review, no match), from the scores. */
public final class Decision {
    // Limit: these thresholds were chosen after seeing the scores of the 40 sample reviews.
    static final int NO_MATCH_FLOOR = 40;
    static final int REVIEW_MARGIN = 10;
    static final int HIGH_SCORE = 60;
    static final int HIGH_MARGIN = 30;
    static final String NO_CANDIDATE_REASON = "no job matches the author's name, email or a named relative";

    /** The outcome for one review, with the reasons that explain it. */
    public record Result(String outcome, String confidence, String jobId, String runnerUp, List<String> reasons) {}

    private Decision() {}

    public static Result decide(Review review, List<Job> jobs, Instant now) {
        String junk = Filters.junkReason(review, now);
        if (junk != null) return result("no match", "none", List.of(junk), List.of(), null);

        List<Candidate> cands = Scoring.scoreCandidates(review, jobs);
        if (cands.isEmpty()) return result("no match", "none", List.of(NO_CANDIDATE_REASON), cands, null);

        Candidate top = cands.get(0);
        Candidate second = cands.size() > 1 ? cands.get(1) : null;
        Integer margin = second == null ? null : top.score() - second.score();

        if (top.score() < NO_MATCH_FLOOR) {
            return result("no match", "none", List.of("best candidate " + top.jobId() + " scores " + top.score()
                    + ", below the floor of " + NO_MATCH_FLOOR), cands, top);
        }
        if (second != null && margin <= REVIEW_MARGIN) {
            return result("needs review", "low", List.of("top two candidates are within " + REVIEW_MARGIN
                    + " points: " + top.jobId() + " " + top.score() + ", " + second.jobId() + " " + second.score()),
                    cands, top);
        }

        // Causes that keep a matched candidate from high. Each is listed in the reasons.
        Reason identity = identityOf(top);
        List<String> causes = new ArrayList<>();
        if (!(identity.text().startsWith("name exact") || identity.text().startsWith("name close"))) {
            causes.add("identity is not an exact or close name match (" + identity.text() + ")");
        }
        for (Candidate c : cands.subList(1, cands.size())) {
            if (identityOf(c).points() > identity.points()) {
                causes.add("a runner-up has a stronger identity match");
                break;
            }
        }
        for (Reason r : top.reasons()) {
            if (r.points() < 0 || r.text().equals(Scoring.CLICK_AFTER_REVIEW)) {
                causes.add("a signal contradicts the match (" + r.text() + ")");
                break;
            }
        }
        // A click older than the last click tier earns nothing, so it is weak evidence.
        Instant topClick = jobs.stream().filter(j -> j.jobId().equals(top.jobId())).findFirst().orElseThrow().clickedAt();
        boolean hasClickReason = top.reasons().stream().anyMatch(r -> r.signal().equals("click"));
        if (topClick != null && !hasClickReason) {
            causes.add("link clicked more than 7 days before the review, too old to count");
        }
        if (top.score() < HIGH_SCORE) causes.add("score " + top.score() + " is under " + HIGH_SCORE);
        if (second != null && margin < HIGH_MARGIN) causes.add("margin " + margin + " is under " + HIGH_MARGIN);

        if (!causes.isEmpty()) return result("matched", "medium", causes, cands, top);
        String clear = "clear winner, score " + top.score() + (second == null ? "" : ", margin " + margin);
        return result("matched", "high", List.of(clear), cands, top);
    }

    private static Reason identityOf(Candidate c) {
        for (Reason r : c.reasons()) {
            if (r.signal().equals("identity")) return r;
        }
        throw new IllegalStateException("candidate without an identity signal: " + c.jobId());
    }

    /** Assemble the result. The top candidate's signals follow the decision reason. */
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

    private static String signed(int points) {
        return String.format("%+d", points);
    }
}
