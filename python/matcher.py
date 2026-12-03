"""The review matcher: load the two CSVs, decide every review, and write results.csv and no_match.csv.

Run from the project root: python3 python/matcher.py
The phases live in names.py, filters.py, scoring.py and decision.py. This file re-exports the
names the tests use, so test_matcher.py has one import point.
"""
import csv
from datetime import datetime, timezone
from pathlib import Path

from decision import decide
from filters import TEST_PHRASES, OFFERED_WORDS, OTHER_SERVICES, eligible_jobs, junk_reason
from names import NICKNAMES, levenshtein, name_match
from scoring import score_candidates

DATA = Path(__file__).resolve().parent.parent / "data"

def parse_ts(s):
    """A date or UTC datetime -> aware UTC datetime. Blank -> None."""
    s = (s or "").strip()
    if not s:
        return None
    try:
        # Python < 3.11 rejects a trailing Z, so swap it first.
        dt = datetime.fromisoformat(s.replace("Z", "+00:00"))
    except ValueError:
        raise ValueError("bad timestamp: %r" % s)
    return dt.replace(tzinfo=timezone.utc) if dt.tzinfo is None else dt.astimezone(timezone.utc)


def _load(filename, ts_fields):
    """Read a CSV from data/ and parse its timestamp columns. Blank becomes None."""
    with open(DATA / filename, encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    for row in rows:
        for field in ts_fields:
            row[field] = parse_ts(row[field])
    return rows


def load_jobs():
    """Load jobs.csv, with its timestamps parsed."""
    return _load("jobs.csv", ("job_started_at", "review_requested_at", "review_link_clicked_at"))


def load_reviews():
    """Load reviews.csv, with posted_at parsed."""
    return _load("reviews.csv", ("posted_at",))



RESULT_COLUMNS = ("review_id", "author_name", "outcome", "confidence", "job_id", "customer_id", "customer_name", "runner_up", "reasons")


def customer_id(job):
    """The customer key is the phone number: one per customer in the sample, never blank. Name is
    not used, because two customers share a name (John Smith) and one customer has two names
    (Sarah Johnson / Sarah Chen on 555-0101). Blank phone -> "" (none in the sample).
    Limit: no normalization of phone formats; add digits-only matching if the feed mixes formats."""
    return (job.get("customer_phone") or "").strip()
RESULTS_PATH = DATA.parent / "docs" / "findings" / "results.csv"


def result_rows(reviews, jobs, now=None):
    """One row per review, in input order. job_id and customer_name are filled only for a matched review."""
    jobs_by_id = {j["job_id"]: j for j in jobs}
    rows = []
    for review in reviews:
        d = decide(review, jobs, now)
        job = jobs_by_id.get(d["job_id"], {})
        rows.append({
            "review_id": review["review_id"], "author_name": review["author_name"],
            "outcome": d["outcome"], "confidence": d["confidence"],
            "job_id": d["job_id"] or "", "customer_id": customer_id(job), "customer_name": job.get("customer_name", ""),
            "runner_up": d["runner_up"] or "", "reasons": " | ".join(d["reasons"]),
        })
    # A job claimed by two reviews is flagged, not downgraded: one job can have reviews from several
    # sites or from several people in a household (PRD R8). Only matched rows have a job_id, so
    # needs-review rows are skipped.
    by_job = {}
    for row in rows:
        if row["job_id"]:
            by_job.setdefault(row["job_id"], []).append(row["review_id"])
    for row in rows:
        others = [rid for rid in by_job.get(row["job_id"], []) if rid != row["review_id"]]
        if others:
            row["reasons"] += " | shared job: also matched by " + ", ".join(others)
    return rows


def no_match_row(r):
    """A no_match.csv line. The first entry of reasons is why the review got no match; the rest are the top candidate's signals."""
    return (r["review_id"], r["author_name"], r["reasons"].split(" | ")[0])


def write_results(path=RESULTS_PATH):
    """Write results.csv and no_match.csv from the current matcher output."""
    rows = result_rows(load_reviews(), load_jobs())
    with open(path, "w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=RESULT_COLUMNS)
        writer.writeheader()
        writer.writerows(rows)
    with open(Path(path).with_name("no_match.csv"), "w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(("review_id", "author_name", "reason"))
        writer.writerows(no_match_row(r) for r in rows if r["outcome"] == "no match")
    return rows


def main():
    """Run the matcher and print a count of each outcome."""
    rows = write_results()
    counts = {}
    for r in rows:
        key = r["outcome"] if r["outcome"] != "matched" else "matched (%s)" % r["confidence"]
        counts[key] = counts.get(key, 0) + 1
    print("wrote %s: %s" % (RESULTS_PATH.name, ", ".join("%d %s" % (n, k) for k, n in sorted(counts.items()))))


if __name__ == "__main__":
    main()
