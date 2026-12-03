# Gaps analysis

Open questions and gaps from the review-to-job mapping work, with a recommended fix for each. Re-checked against the code and docs at commit `788d0d0` (branch `analysis`).

Priority: **High** = can fail or mislead a grader. **Medium** = weakens the on-site explanation. **Low** = polish.
Status: **Open**, **Partly done**, or **Done** (checked in the repo).

| #   | Gap                                                                 | Priority | Status      | Recommendation                                                                               | Effort |
| --- | ------------------------------------------------------------------- | -------- | ----------- | -------------------------------------------------------------------------------------------- | ------ |
| G1  | The tests fail on any data other than the original sample           | High     | Done        | Sample checks carry a `[sample-specific]` tag in `test_matcher.py`, with a header note on what to do | —      |
| G2  | The data is not in the repo, so the project can't run as cloned     | High     | Partly done | README Run section names it, but only under Inputs. Move the note to the top of Run          | S      |
| G3  | Weights and thresholds were tuned on the 40 reviews, with no labels | Medium   | Partly done | `Limit:` comments renamed (`scoring.py`, `decision.py`, `filters.py`, `names.py`). The 7-day stale-click cap is in the writeup decision rules. Still no labels | S / M  |
| G4  | "Needs review" (5 reviews) has no output or next step               | Medium   | Open        | Decide: write `needs_review.csv`, or document that `results.csv` is the queue                | S      |
| G5  | "No match" has no suggested action (discard vs. look up by hand)    | Low      | Open        | Skip unless the prompt asks                                                                  | S      |
| G6  | `write_results` fails if `docs/findings/` is missing                | Low      | Open        | `mkdir(parents=True, exist_ok=True)` before writing (not in `write_results` yet)             | S      |
| G7  | `AGENTS.md` doesn't give the `no_match.csv` columns                 | Low      | Open        | Add one clause to the Results row (line 19)                                                  | S      |
| G8  | `docs/writeup.md` Results section not re-read after the path move   | Low      | Done        | Re-checked: each `results.csv` mention is a link or a bare name in prose                     | —      |
| G9  | No timing or address signal beyond what `jobs.csv` has              | Info     | Done        | Writeup "What I'd do next" already notes the missing address                                 | —      |
| G10 | Stale counts in the writeup and plan after the 788d0d0 changes      | High     | Done        | Writeup results table, R03 row, Limits lines; plan lines 66 and 68 now say 19 high / 12 medium | —      |
| G11 | Writeup says R03/R07 and R29/R38 "resolve to one job each" without the new flag | Medium | Done | Writeup Limits and R03 row now mention `shared job: also matched by …` on both rows | —      |
| G12 | The prompt asks for the customer too, but `results.csv` has no customer ID | High | Done | `customer_id` column added to `results.csv`, keyed on phone (`customer_id` in `customer_id()`) | —      |
| G13 | Docs say repeat customers are grouped by phone, but the matcher never reads phone | High | Done | The matcher now keys customers on phone (see G12), so the docs are correct | —      |
| G14 | `co` is dropped as a business suffix, so a surname Co would be stripped | Low | Done | Removed `co` from `BUSINESS_SUFFIXES`. `Acme Co` no longer matches `Acme`, and the test pins it | —      |
| G15 | `test_matcher.py` is about 770 lines in one file | Info | Deferred | Keep one file: the README, `AGENTS.md` and the mutation check all name it. Split only if it keeps growing | —      |
| G16 | Helpers and loaders had no docstrings | Low | Done | One-line docstrings added to `levenshtein`, `_has_word`, `_load`, `load_jobs`, `load_reviews`, `write_results`, `main` | —      |
| G17 | `results.csv` has no score column, so medium rows often need the signal points added by hand | Low | Open | Add `score` and `margin` columns in Python and Java, labeled as ranking scores, not probabilities | S / M |

## Details

### G1: Tests are tied to the sample

`check_loaders` asserts 100 jobs and 40 reviews. `check_results` compares `docs/findings/results.csv` and `no_match.csv` on disk with the matcher's current output. With different data, the tests report `results.csv is stale` or a count mismatch even though the matcher is fine. The message at `test_matcher.py:710` does not say "sample-specific".

- **Fix:** Keep the checks, since they catch real drift on the original data. Make the messages say "sample-specific: run `python3 python/matcher.py` first, or expect count failures on other data". Add the same line to the grader instructions.
- **Not recommended:** Dropping the on-disk comparison. It is the guard against a stale committed `results.csv`.

### G2: Data not published

`data/reviews.csv`, `data/jobs.csv` and `data/README.md` are gitignored (employer data). A fresh clone can't run anything. The README now says so at line 26, under Inputs, and `.gitignore` has a comment.

- **Fix:** Put this in the first lines of the README Run section, not only under Inputs. The grader email already says it. Hand the grader the CSVs out of band.

### G3: Overfit thresholds

`NO_MATCH_FLOOR`, `REVIEW_MARGIN`, `HIGH_SCORE`, `HIGH_MARGIN`, the click tiers and the service map were chosen after seeing the 40 scores. The `Limit:` comments are at `matcher.py` lines 136, 190 and 323, and at line 386 for the stale-click cap added in `788d0d0`. The stale-click cap is new, and it changed two outcomes (R03 and R25 moved from high to medium), so it belongs in the writeup Limits too. The original gap note cited lines 190 and 323, which still point at the right comments.

- **Fix (cheap):** Add a "Limits" bullet in `docs/writeup.md` quoting those comments, including the 7-day cap, so it is said out loud before the grader asks.
- **Fix (better, optional):** Hand-label about 10 reviews from `results.csv` and report how many the matcher agrees with. This gives a number instead of a claim. It is not required by the prompt.

### G4: Needs-review has no home

5 reviews end as `needs review (low)` (R06, R18, R19, R21, R23). They appear in `results.csv` with both candidates' signals, but nothing separates them.

- **Option A (recommended):** Document that `results.csv` is the queue, filtered on `outcome == needs review`. No code.
- **Option B:** Write `needs_review.csv` the same way as `no_match.csv`. About 5 lines in `write_results`, plus a test line.

### G5: No-match actions

`no_match.csv` gives the reason only. A "suggested action" column (discard junk, look up by hand) is easy but invents a policy the prompt doesn't ask for. Skip it.

### G6: Missing output directory

The directory is committed, so this only bites if someone deletes it. `write_results` does not create it yet. One line removes the failure mode:

```python
Path(path).parent.mkdir(parents=True, exist_ok=True)
```

### G7: AGENTS.md columns

Add "(`no_match.csv`: `review_id`, `author_name`, `reason`)" to the Results row in `AGENTS.md` (line 19).

### G8: Doc polish (done)

`grep -n "results.csv" docs/writeup.md` shows only links and bare names in prose. No change needed.

### G9: Address signal (done)

The writeup's "What I'd do next" says address matching is an upgrade if the real system has addresses.

### G10: Stale counts (new)

The matcher now gives 19 high, 12 medium, 5 needs review, 4 no match (`docs/findings/results.csv`). These docs still quote the old 21 high / 10 medium split:

- `docs/writeup.md:67`: "The 21/10/5/4 split looks good here by construction."
- `docs/writeup.md:73`: "Its 21/10/5/4 counts ..."
- `docs/plans/01-review-mapping.md:66`: "31 matched (21 high, 10 medium)"
- `docs/plans/01-review-mapping.md:68`: "40 rows: 21 high, 10 medium, 5 needs review, 4 no match"

The plan should be updated too, since `AGENTS.md` says to update the plan when a decision changes.

- **Fix:** Change the four lines to 19 high / 12 medium (31 matched total stays the same). Writeup line 73 also needs the new counts. Check the writeup Results section for any other numbers.

### G11: Shared jobs in the writeup (new)

Writeup line 70 says "Two pairs of reviews resolve to one job each (R03/R07 and R29/R38). The PRD allows it, but a person should confirm." That is still true, but the CSV now shows the flag on both rows, so the writeup should point to it.

- **Fix:** Add "the matcher flags both rows with `shared job: also matched by …`" to that bullet.

### G12: No customer ID in the output (done)

The exercise prompt asks us to find "which job (and which customer) it's about" (`data/README.md`). `results.csv` gives `customer_name`, which is copied from the matched job row. There is no ID, so repeat customers are not grouped. R01 ("Sarah Johnson") and R14 ("Sarah Chen") are on the same phone (`555-0101`) and email, but the output shows two different names.

- **Fix:** Build a customer key from `customer_phone` (standard library, a few lines), and add a `customer_id` column to `results.csv`. Phone is the most reliable key in the data. Check the other shared-phone cases, such as J005 and J087 (Olivia Reed, `555-0505`), before relying on it.
- **Shortcut:** Keep the name, and say so in the writeup. That leaves the prompt's customer question only partly answered.

### G13: Docs describe phone matching that the code doesn't do (done)

`dataset_analysis.md` and `relationship_diagram.md` say repeat customers are grouped "by name, email or phone". `matcher.py` reads only `customer_name` and `customer_email`. A grep for `phone` in `matcher.py` returns nothing. The docs claim more than the code does.

- **Fix:** Implement the phone key from G12 and keep the docs. Or correct the docs to say phone is recorded but not used.
- The diagram also leaves a conflict rule open (a conflict rule, not yet logged): if two rows share a phone but have different names, which name wins?

## Recommended order

1. G10 (stale counts in writeup and plan): the grader may check these against the CSV.
2. G12 and G13 (customer key, and the phone claim in the docs): the prompt asks for the customer, so this comes before the polish.
3. G2 and G1 (README note, test message): protect the grader's first run.
3. G3, G9 and G11 (writeup limits): get ahead of the questions on-site.
4. G4 (decision on needs-review).
5. G6 and G7 (small polish, one commit).
