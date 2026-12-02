"""Phase 3: score each job a review could be about. Each signal adds points and a reason.

Scoring ranks candidates; it never picks an outcome (that is decision.py).
"""
import re

from filters import eligible_jobs
from names import name_match, normalize


# --- Phase 3: scoring ---------------------------------------------------------
# Each signal adds points with a reason. Scoring ranks candidates; it never picks an outcome.
# ponytail: the weights, click tiers and service map are tuned on the 40-review sample with
# no labels, so they may be overfit. Upgrade path: tune from reviewer corrections.
NAME_POINTS = {"exact": 40, "close": 30, "partial": 15}
EMAIL_POINTS = 30
RELATIVE_POINTS = 20
CLICK_TIERS = ((1, 40), (6, 30), (48, 20), (168, 10))  # (hours before the review, inclusive; points)
REQUEST_POINTS, REQUEST_WINDOW_HOURS, BEFORE_REQUEST_POINTS = 10, 72, -20
RECENT_POINTS, RECENT_DAYS = 5, 30
CLICK_AFTER_REVIEW = "link clicked after the review"
SERVICE_MATCH_POINTS, SERVICE_MISMATCH_POINTS, CREW_POINTS = 20, -30, 10

# Stems match at a word start, so "electricity" also hits "electric": a known false positive.
SERVICE_PATTERNS = {
    "HVAC": r"\b(?:hvac|furnace|heat ?wave|air condition|thermostat)|\bac\b|\ba/c\b",
    "plumbing": r"\b(?:plumb|leak|sink|pipe|water heater|drain|toilet|faucet)",
    "electrical": r"\b(?:electric|panel|wiring|rewir|breaker|outlet)",
    "roofing": r"\b(?:roof|shingle)",
    "bathroom remodel": r"\bbathroom",
    "kitchen remodel": r"\bkitchen",
}
# "remodel" and "reno" name no room, so they count for both remodel types, but only when the
# text names neither bathroom nor kitchen.
GENERIC_REMODEL = r"\b(?:remodel|reno)"
REMODELS = {"bathroom remodel", "kitchen remodel"}
RELATIVE_RE = re.compile(
    r"\b(?i:my (?:husband|wife|son|daughter|mother|father|mom|dad|brother|sister|neighbor|friend|tenant|boss))"
    r"\s+([A-Z][a-z]+)"
)


def services_in(text):
    """The set of our service types a review text points to."""
    low = text.lower()
    found = {service for service, pattern in SERVICE_PATTERNS.items() if re.search(pattern, low)}
    if re.search(GENERIC_REMODEL, low) and not (found & REMODELS):
        found |= REMODELS
    return found


def _first_name(name):
    """First name after normalize (accents, nickname map), or None. Mapping both sides makes
    "Bob" and "Robert" equal."""
    tokens, _, _ = normalize(name or "")
    return tokens[0] if tokens else None


def _email_keys(author):
    """Keys like 'lisastevens' and 'lstevens' from an author with a full first and last name."""
    tokens, _, raw_first = normalize(author or "")
    if len(tokens) < 2 or len(raw_first) < 2 or len(tokens[-1]) < 2:
        return set()
    return {raw_first + tokens[-1], raw_first[0] + tokens[-1]}


def _identity(author, job, email_keys, relative):
    """Best (points, reason) for 'is this job about this author', or None. Ties keep the first
    source in the order name, email, relative."""
    best = None
    level, why = name_match(author, job.get("customer_name") or "")
    if level != "none":
        best = (NAME_POINTS[level], "name %s (%s)" % (level, why))
    local = re.sub(r"[^a-z]", "", (job.get("customer_email") or "").split("@")[0].lower())
    # A partial name never has an email key and a close name ties at 30, so email only counts
    # when no name matched.
    if local and local in email_keys and best is None:
        best = (EMAIL_POINTS, "email local part matches the author")
    if relative and _first_name(relative) == _first_name(job.get("customer_name")) and (best is None or RELATIVE_POINTS > best[0]):
        best = (RELATIVE_POINTS, "text names a relative called %s" % relative)
    return best


def _timing(posted, job):
    """Click, request and recency signals for a review posted at `posted` (an aware datetime)."""
    reasons = []
    click, requested, started = job["review_link_clicked_at"], job["review_requested_at"], job["job_started_at"]
    if click is not None:
        hours = (posted - click).total_seconds() / 3600
        if hours < 0:
            reasons.append(("click", 0, CLICK_AFTER_REVIEW))
        else:
            for limit, points in CLICK_TIERS:
                if hours <= limit:
                    reasons.append(("click", points, "link clicked %.1fh before the review" % hours))
                    break
    if requested is not None:
        hours = (posted - requested).total_seconds() / 3600
        if hours < 0:
            reasons.append(("request", BEFORE_REQUEST_POINTS, "review posted before the request was sent"))
        elif click is None and hours <= REQUEST_WINDOW_HOURS:
            reasons.append(("request", REQUEST_POINTS, "request sent %.0fh before, no click" % hours))
    # Jobs that started after the review were already ruled out by eligible_jobs.
    if started is not None and (posted - started).total_seconds() <= RECENT_DAYS * 86400:
        reasons.append(("recent", RECENT_POINTS, "job started within %d days" % RECENT_DAYS))
    return reasons


def score_candidates(review, jobs):
    """Rank the jobs a review could be about. Returns [{"job_id", "score", "reasons"}],
    best first (ties by job_id). reasons is a list of (signal, points, text). Jobs that started
    after the review are ruled out first (eligible_jobs); jobs with no identity signal are not
    candidates. Jobs must carry all the CSV keys (None when blank)."""
    eligible, _ = eligible_jobs(review, jobs)
    text = review.get("review_text") or ""
    low = text.lower()
    posted = review.get("posted_at")
    author = review.get("author_name") or ""
    email_keys = _email_keys(author)
    match = RELATIVE_RE.search(text)
    relative = match.group(1) if match else None
    services = services_in(text)
    candidates = []
    for job in eligible:
        identity = _identity(author, job, email_keys, relative)
        if identity is None:
            continue
        reasons = [("identity",) + identity]
        if posted is not None:
            reasons += _timing(posted, job)
        if services:
            if job["service_type"] in services:
                reasons.append(("service", SERVICE_MATCH_POINTS, "text matches %s" % job["service_type"]))
            else:
                reasons.append(("service", SERVICE_MISMATCH_POINTS,
                                "text points to %s, job is %s" % ("/".join(sorted(services)), job["service_type"])))
        crew = (job.get("crew_member") or "").strip()
        if crew and re.search(r"\b%s\b" % re.escape(crew.lower()), low):
            reasons.append(("crew", CREW_POINTS, "crew member %s named" % crew))
        candidates.append({"job_id": job["job_id"], "score": sum(r[1] for r in reasons), "reasons": reasons})
    candidates.sort(key=lambda c: (-c["score"], c["job_id"]))
    return candidates
