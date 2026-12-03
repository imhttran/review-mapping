# Review Mapping

Working out which Job, and so which Customer, each homeowner Review is about.

## Language

### Parties

**Business**:
A home service company that does Jobs and receives Reviews. The exercise prompt calls these "our customers".
_Avoid_: Customer, client

**Customer**:
The household or contact a Job is done for, identified by phone number. One Customer may go by several names; that a shared phone always means one household is unverified.
_Avoid_: Homeowner (as a separate term), client, person

**Author**:
The name shown on a Review. It need not be the Customer's name.
_Avoid_: Reviewer, customer

**Relative**:
Someone named in a Review's text, other than the Author, who is the Customer. Used loosely: it covers family and also a neighbor, friend, tenant or boss.

**Crew member**:
The person who led the work on a Job.
_Avoid_: Technician, worker

### Records

**Review**:
A homeowner's posted feedback: an Author, a time, a rating and free text. It is about at most one Job.

**Job**:
One piece of service work for a Customer. A Job may have several Reviews, and stays matchable even if cancelled, estimate-only or in progress.
_Avoid_: Order, appointment

**Review request**:
The message asking a Customer to review a Job, containing the review link.

### Matching

**Eligible job**:
A Job not known to have started after the Review was posted.

**Candidate**:
An Eligible job that has an Identity signal for the Review.
_Avoid_: Eligible job (as a synonym)

**Signal**:
One piece of evidence for or against a Candidate, such as a link click, a service clue or a Crew member named.

**Identity signal**:
The evidence that a Job's Customer is the one behind a Review: the Author's name, the Customer's email, or a named Relative.

**Score**:
The weight of a Candidate's Signals taken together. It ranks Candidates and is not a probability.

**Runner-up**:
The second-ranked Candidate.

### Results

**Outcome**:
The single result every Review gets: Matched, Needs review or No match.

**Matched**:
The Outcome naming one Job, with High or Medium confidence.

**Needs review**:
The Outcome where a person has to decide because the top Candidates are too close to call. "Review" here means a human check, not a Review.

**No match**:
The Outcome naming no Job, because the Review is Junk or nothing plausible fits. A valid result.
_Avoid_: Unmatched, failed

**Confidence**:
How much doubt remains in an Outcome: High or Medium for Matched, Low for Needs review, None for No match.

**Junk**:
A Review that should not be matched to any Job: a test, a placeholder Author, a future posting time, or a service the Business does not offer.
_Avoid_: Spam, fake

**Shared job**:
A Job matched by more than one Review.
_Avoid_: Duplicate
