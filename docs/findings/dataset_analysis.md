# Data analysis findings

Profile of `data/jobs.csv` (100 rows) and `data/reviews.csv` (40 rows), done before building the matcher. Nothing in `data/` was modified. Counts come from a throwaway stdlib script, not committed. Names were normalized (accents, hyphens, case) before comparing.

## Corrections from the first version

- `job_started_at` is date-only in all 100 rows. The mix of dates and UTC datetimes is in `review_link_clicked_at` and `posted_at`.
- `customer_email` has 86 distinct non-blank values, plus 1 blank (J007).
- Only 2 review texts name a crew member (R39 "Eric", R40 "Marcus"), not 5.
- Reference date is 2026-12-02. R28 (2027-02-15) is still in the future.
- R18 matches 3 same-name jobs (J018, J019, J056), not 2.
- R37 and R33 are not unmatched. See Missed matches.

## Jobs

| Field | Finding |
| --- | --- |
| `job_id` | 100 unique |
| `customer_name` | 84 distinct, so repeat customers exist. Same-name pairs with the same service type: Sarah Johnson (plumbing x2), Daniel Kim (HVAC x2) |
| `customer_email` | 1 blank (J007). 86 distinct non-blank, and emails repeat across a customer's jobs (3x for sjohnson, dkim, pnguyen). Reviews have no email, so it can't be used to join |
| `customer_phone` | Repeats across a customer's jobs and is a better repeat-customer key than name. J001, J014 and J015 share `555-0101` and `sjohnson@email.com`. J014 is under the name "Sarah Chen", so name matching treats it as a different customer. Reviews have no phone either. |
| `job_status` | 94 completed, 3 in_progress, 2 cancelled, 1 estimate_only |
| `service_city` | Austin 70, Cedar Park 13, Round Rock 12, Pflugerville 5 |
| `service_type` | plumbing 36, HVAC 26, electrical 19, roofing 11, bathroom remodel 7, kitchen remodel 1 |
| `crew_member` | Marcus 33, Diego 27, Eric 26, Hector 11, three singletons (Travis, Casey, Sam) |
| `review_requested_at` | 21 blank. Gap from job start is 0–3 days for most jobs, up to 10 at the top end. Only 1 request is dated 2025 (J025), the other 78 are 2026 |
| `review_link_clicked_at` | 45 blank, 55 clicked. Every click has a request (0 clicks without one) |
| `job_started_at` | Date-only, 2024-08 to 2026-06, with 73 of 100 in 2026-05. Because it is date-only, "started after the review" can only be checked to the day. |

Only 76 jobs are completed and have a request or click. Those are the realistic candidates for a review. The 6 non-completed jobs (J033, J034, J069, J076, J084, J094) are unlikely targets.

Names to normalize in jobs: `José Hernández`, `Tomás García`, `Lisa O'Connor`, `Megan O'Brien`. Business suffixes (`Inc`) also need stripping. Do not strip `Jr`: J017 "John Smith Jr" is a different person from J018, J019 and J056 "John Smith".

## Reviews

| Field | Finding |
| --- | --- |
| `source` | google 39, facebook 1 |
| `rating` | 5-star 31, 4-star 7, 2-star 1, 1-star 1 |
| `author_name` | 39 distinct. Linda Garcia posted twice |
| `posted_at` | 2024-11 to 2027-02. R28 is dated 2027-02-15, after today (2026-12-02) |
| Contact fields | No email, phone or city on any review |

Text signals are sparse. Two reviews name a crew member (R39 "Eric", R40 "Marcus"). One names a city (R39, Cedar Park).

## Relationship between the two tables

- **No shared key.** `reviews.csv` has no job ID, customer ID, email or phone. The only link is the matcher's decision, recorded in `results.csv`.
- **Cardinality.** A review links to at most one job. A job can have several reviews. Of 40 reviews, 31 are matched to 29 distinct jobs. J003 and J029 each have two reviews.
- **Customers.** There is no customer table. Customer details repeat across job rows, so the phone number is the customer key (`customer_id` in `results.csv`). J001, J014 and J015 share `555-0101`, so Sarah Johnson and Sarah Chen are one customer. Reviews carry no customer fields, so they connect only through the job.
- **Diagram.** [relationship_diagram.md](relationship_diagram.md) has the Mermaid ER diagram.

## Matching-relevant findings

**Exact normalized name match against jobs (candidates per review):**

| Candidates | Reviews |
| --- | --- |
| 0 | 11 |
| 1 | 18 |
| 2 | 6 |
| 3 | 5 |

So 29 reviews have an exact-name candidate, but only 18 are unambiguous by name. The other 11 need other signals.

**Reviews with no exact-name candidate (11):**

| Review | Author | Kind | Note |
| --- | --- | --- | --- |
| R07 | Jenifer Walsh | typo | Likely Jennifer Walsh, 4-star bathroom remodel. Same job as R03 (see Discussion) |
| R08 | Mike | first name only | Electrician, breaker panel |
| R10 | J. Anderson | initial | Garage wiring. Timing matches J010 James Anderson (+12 min) |
| R20 | K. Anderson | initial | Garage rewiring. Timing matches J020 Karen Anderson (+30 min) |
| R15 | Sarah J. | initial | Plumbing, same-day fix. Likely J015 |
| R16 | Yamamoto Henry | swapped order | HVAC replacement. Matches J016 Henry Yamamoto (+44h) |
| R37 | Lisa Stevens | no job under this name | Plumbing. Matches J035 Lisa O'Connor (+30 min), and J035's email is `lstevens@` |
| R28 | QA Test | test data | "Test review please ignore", dated 2027 |
| R31 | happycustomer22 | handle | Generic text, no usable signal |
| R32 | John Doe | placeholder | "Great service.", no signal |
| R33 | ACME Industries Inc | business | Office HVAC. Matches J031 after stripping `Inc`, but posted about 6 days after the click |

**Timing against link clicks** (exact-name pairs only):
- 7 reviews were posted within 30 minutes of the job's click (R05, R19, R27, R01, R14, R36, R40). This is the strongest signal in the data. R19 is a conflict case; see Discussion.
- 14 pairs fall within 0–48 hours after a click. Many cluster around 24 hours.
- For some repeat customers, timing is the only thing separating their jobs. Example: R18 matches a name on three jobs (J018 at 3h, J019 at 25.5h, J056 with no click).
- R29 posted 48.5 hours *before* the click on J029, so name matches but timing doesn't.
- 4 reviews are posted before a same-name job started (R03 vs J041, R12 vs J053, R25 vs J026, R26 vs J061). Those jobs can be ruled out, which narrows the ambiguous ones.
- R36 and J034 pair up by name and click time, but J034 is `estimate_only`. Kept as a candidate (PRD R6, implication 6).

**Missed matches** (resolved by the rules above):

| Review | Author | Candidate | Timing | Text | Confidence | Notes |
| --- | --- | --- | --- | --- | --- | --- |
| R10 | J. Anderson | J010 James Anderson | +12 min | Garage wiring, electrical | High | Only J010 is within the window |
| R20 | K. Anderson | J020 Karen Anderson | +30 min | Garage rewiring, electrical | High | Both Andersons are Cedar Park electrical; timing separates them |
| R37 | Lisa Stevens | J035 Lisa O'Connor | +30 min | Plumbing | Medium–high | Job email `lstevens@` supports the name link |
| R15 | Sarah J. | J015 Sarah Johnson | No click on J015 | Plumbing, same day | Medium | J001 is ruled out (started 2026-05-28, after the review). J055 is electrical |
| R26 | Anna Schmidt | J027 Anna Schmidt | No click | Plumbing, "years ago" | High (matcher) | J061 is ruled out (started after the review). J027 started 2024-08. Single exact candidate with a matching service, no click, so the matcher calls it high. Same as R02 and R04 |
| R25 | David Park | J025 David Park | +61 days | HVAC, "last fall" | Medium (matcher) | J026 is ruled out. The click is older than the 7-day tier, so the matcher now caps it at medium ("too old to count"). The 48h window is a heuristic, not a hard rule |
| R33 | ACME Industries Inc | J031 ACME Industries | ~6 days | Office HVAC | High (matcher, tested) | Name matches after suffix stripping. The click is 145h before, inside the 168h tier, so it earns 10 points only. The test expects high |

## Discussion cases

- **R19, Patricia Nguyen.** Timing points to J039 (HVAC, +10 min). The text, "installed our new water heater", is plumbing and fits J040 (+386h). Text contradicts timing. Keep J039 as the candidate with lowered confidence (PRD R6, implication 6), and explain it in the writeup.
- **R03 and R07, Jennifer Walsh.** Both describe a bathroom remodel and point to J003. R03 is on Google and R07 on Facebook, about 59 and about 102 days after J003's click. This looks like two reviews for one job. The matcher flags J003 as shared on both rows ("shared job: also matched by …") and does not downgrade either for it. R03 is medium because its click is older than 7 days.
- **R29 and R38, Brian Wright (J029).** Both reviews are matched to J029, so the matcher flags the job as shared on both rows. R29 is medium (posted before the click); R38 is medium (relative).
- **R30, Tom Anderson.** Mentions painters, a service not offered. The matcher gives no match ("service not offered"). The HVAC job J030 is not a fit for this text.
- **R06, Bob Miller.** "Bob" maps to "Robert", which gives three candidates (J006, J007, J059). The matcher returns needs review, so this is a correct ambiguity.
- **R23, Linda Garcia.** Praises her husband Carlos's electrical panel, which is J013 (Carlos Mendoza Ruiz). The author is not the customer. Possible match to J013, flagged as third-party.
- **R38, Mary Wright.** Says "my son Brian" needed AC help. J029 is Brian Wright (HVAC), about 94h after the click. R29 already reviews J029 from Brian Wright, so J029 may have two reviews.
- **R35, Mark Stevens (1-star).** Candidates J033 (cancelled, +51h) and J047 (+1800h). A negative review on a cancelled job tests implication 7.
- **R34, Vincent Romano (2-star).** Matches J032 at +79h, outside the 48h window. The review also names a competitor, "Sparkle Plumbing".
- **R36, Rebecca Stone.** Matches J034, an `estimate_only` job, at +12 min. Kept as a candidate (PRD R6).

## Implications for the matcher

1. Name alone isn't enough: 11 reviews have 2–3 same-name jobs.
2. Timing is the strongest disambiguator. The 48h window is a heuristic; R25 (+61 days) shows it can be exceeded when the text clearly fits. Rule out jobs that started after the review, to the day.
3. Name normalization needs: typos (Jenifer), initials (J., K., Sarah J.), swapped order, first-name-only, accents, business suffixes. Keep suffixes that identify people (`Jr`).
4. Phone is a useful customer key for jobs, but reviews carry no phone, so it cannot join directly.
5. Soft signals (service type in text, crew name, rating) are tie-breakers only. A text/timing conflict (R19) lowers confidence and is noted in the writeup.
6. Some reviews should stay unmatched: R28 (test), R31 (handle), R32 (John Doe, no signal). Third-party reviews (R23, R38) are low confidence. Never force a match.
7. Keep cancelled, estimate_only and in_progress jobs as candidates (PRD R6): unhappy and estimate-only customers do leave reviews. Lower confidence only when timing or text contradicts the job.
