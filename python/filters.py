"""Phase 2: junk reviews, and jobs that started after the review was posted (ruled out)."""
import re
from datetime import datetime, timezone

from names import normalize


# --- Phase 2: filters ---------------------------------------------------------
# Limit: these lists are small and tuned to the 40-review sample. They err toward
# missing junk, because a wrongly junked review is dropped for good. Upgrade path: larger
# lists, or a classifier fit on reviewer corrections.
TEST_PHRASES = ("test review",)
PLACEHOLDER_AUTHORS = {"qa test", "john doe"}
# Services we don't offer, as whole words.
OTHER_SERVICES = (
    "paint", "painter", "painters", "painted", "painting",
    "landscape", "landscaping", "landscaper", "landscapers", "lawn", "pest", "fence", "pool",
)
# Word stems for services we do offer. A hit here stops the "service not offered" rule, so a
# remodel review that mentions painting is kept. A false hit only means a missed junk.
OFFERED_WORDS = ("plumb", "hvac", "electric", "roof", "remodel", "bathroom", "kitchen")


def _has_word(text, words):
    """True if any of the words appears in text as a whole word."""
    return re.search(r"\b(?:%s)\b" % "|".join(re.escape(w) for w in words), text) is not None


def junk_reason(review, now=None):
    """Why a review should not be matched to any job, or None. First rule that fires wins."""
    now = now or datetime.now(timezone.utc)
    text = (review.get("review_text") or "").lower()
    if _has_word(text, TEST_PHRASES):
        return "test review"
    tokens, generation, _ = normalize(review.get("author_name") or "")
    # Joined tokens drop business suffixes and map the first token through NICKNAMES.
    if generation is None and " ".join(tokens) in PLACEHOLDER_AUTHORS:
        return "placeholder author"
    posted = review.get("posted_at")
    if posted is not None and posted > now:
        return "posted in the future"
    if _has_word(text, OTHER_SERVICES) and not re.search(r"\b(?:%s)" % "|".join(OFFERED_WORDS), text):
        return "service not offered"
    return None


def eligible_jobs(review, jobs):
    """Split jobs into (eligible, ruled_out). Ruled out = the job started after the review was
    posted (PRD R3). Plain-date starts are midnight UTC, so a same-day review is never ruled out.
    A job or review with an unknown time can't be ruled out."""
    posted = review.get("posted_at")
    eligible, ruled_out = [], []
    for job in jobs:
        start = job["job_started_at"]
        if posted is not None and start is not None and start > posted:
            ruled_out.append(job)
        else:
            eligible.append(job)
    return eligible, ruled_out
