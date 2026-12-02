"""Phase 4: one outcome per review (matched high or medium, needs review, no match) from the scores."""
from filters import junk_reason
from scoring import CLICK_AFTER_REVIEW, score_candidates


# --- Phase 4: confidence and outcomes ------------------------------------------
# ponytail: these thresholds were chosen after seeing the scores of 40 reviews, so the sample
# split looks good by construction. Upgrade path: tune from reviewer corrections.
NO_MATCH_FLOOR = 40   # a top score under this is too thin to name a job
REVIEW_MARGIN = 10    # top two within this many points: needs review
HIGH_SCORE = 60       # high confidence needs at least this score ...
HIGH_MARGIN = 30      # ... and at least this margin over the runner-up
NO_CANDIDATE_REASON = "no job matches the author's name, email or a named relative"


def _identity_of(candidate):
    """(points, reason) of a candidate's identity signal."""
    return next((points, text) for signal, points, text in candidate["reasons"] if signal == "identity")


def _decision(outcome, confidence, reasons, candidates, top=None, job_id=None, show_runner_up=False):
    """Assemble the result. reasons start with why this outcome, then the top candidate's signals,
    and for a needs-review the runner-up's signals too, so a reviewer sees what it was weighed against."""
    if top is not None:
        reasons = list(reasons) + ["%s: %s (%+d)" % (signal, text, points) for signal, points, text in top["reasons"]]
    if show_runner_up:
        reasons = list(reasons) + ["runner-up %s: %s: %s (%+d)" % (candidates[1]["job_id"], signal, text, points)
                                   for signal, points, text in candidates[1]["reasons"]]
    return {
        "outcome": outcome,
        "confidence": confidence,
        "job_id": job_id,
        "runner_up": candidates[1]["job_id"] if len(candidates) > 1 else None,
        "candidates": [(c["job_id"], c["score"]) for c in candidates[:3]],
        "reasons": list(reasons),
    }


def decide(review, jobs, now=None):
    """One outcome per review: matched (high or medium), needs review (low) or no match (none).
    The first rule that fires wins: junk, no candidates, thin evidence, a margin too small to
    call, then matched with the causes (if any) that keep it from high."""
    junk = junk_reason(review, now)
    if junk:
        return _decision("no match", "none", [junk], [])
    candidates = score_candidates(review, jobs)
    if not candidates:
        return _decision("no match", "none", [NO_CANDIDATE_REASON], [])
    top = candidates[0]
    second = candidates[1] if len(candidates) > 1 else None
    margin = top["score"] - second["score"] if second else None
    if top["score"] < NO_MATCH_FLOOR:
        return _decision("no match", "none", ["best candidate %s scores %d, below the floor of %d"
                                               % (top["job_id"], top["score"], NO_MATCH_FLOOR)], candidates, top)
    if second and margin <= REVIEW_MARGIN:
        return _decision("needs review", "low", ["top two candidates are within %d points: %s %d, %s %d"
                                                  % (REVIEW_MARGIN, top["job_id"], top["score"], second["job_id"], second["score"])],
                         candidates, top, show_runner_up=True)
    points, text = _identity_of(top)
    causes = []
    if not text.startswith(("name exact", "name close")):
        causes.append("identity is not an exact or close name match (%s)" % text)
    if any(_identity_of(c)[0] > points for c in candidates[1:]):
        causes.append("a runner-up has a stronger identity match")
    contradiction = next((text for _signal, pts, text in top["reasons"] if pts < 0 or text == CLICK_AFTER_REVIEW), None)
    if contradiction:
        causes.append("a signal contradicts the match (%s)" % contradiction)
    clicked = {j["job_id"]: j["review_link_clicked_at"] for j in jobs}
    if clicked[top["job_id"]] is not None and not any(signal == "click" for signal, _, _ in top["reasons"]):
        # ponytail: a click older than the last click tier (7 days) earns nothing, so a stale click
        # is weak evidence. Only the top candidate is checked.
        causes.append("link clicked more than 7 days before the review, too old to count")
    if top["score"] < HIGH_SCORE:
        causes.append("score %d is under %d" % (top["score"], HIGH_SCORE))
    if second and margin < HIGH_MARGIN:
        causes.append("margin %d is under %d" % (margin, HIGH_MARGIN))
    if causes:
        return _decision("matched", "medium", causes, candidates, top, top["job_id"])
    return _decision("matched", "high", ["clear winner, score %d%s" % (top["score"], "" if second is None else ", margin %d" % margin)],
                     candidates, top, top["job_id"])
