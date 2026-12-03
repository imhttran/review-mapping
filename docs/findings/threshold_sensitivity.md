# Threshold sensitivity

How the four decision thresholds in [python/decision.py](../../python/decision.py) were chosen, and how much the results depend on them. Related: the Limits section of the [writeup](../writeup.md).

## What they mean

They were chosen after looking at the scores of the 40 sample reviews, with no labels. The readings below explain each number in points; they are not a derivation.

| Value | Constant | Rule | In points |
| --- | --- | --- | --- |
| 40 | `NO_MATCH_FLOOR` | A top score below it is _no match_ | An exact name alone (40) |
| 10 | `REVIEW_MARGIN` | Top two within it is _needs review_ | One weak signal, such as a crew member named (10) |
| 60 | `HIGH_SCORE` | Needed for high confidence | An exact name (40) plus a matching service (20) |
| 30 | `HIGH_MARGIN` | Lead needed for high confidence | A click within 6h (30) |

Because the cut-offs were placed after seeing these scores, the 19 high / 12 medium / 5 needs review / 4 no match split is not evidence that they work.

## One threshold at a time

Each threshold was changed alone and the matcher rerun on all 40 reviews.

| Threshold | No change at | Changes |
| --- | --- | --- |
| Floor (40) | 30, 35, 45 | At 50, R23 goes from needs review to no match |
| High score (60) | 50, 55 | At 65, R04 and R26 drop to medium. At 70, R02, R04, R17, R24 and R26 do |
| High margin (30) | 20, 25, 35 | At 40, R17 drops to medium |
| Review margin (10) | none of the values tried | At 5 or 9, R18, R19 and R21 become medium matches. At 15 or 20, R35 goes to needs review |

The review margin is the fragile one: lowering it by one point changes three outcomes.

## Not covered

- The point weights, click tiers and service keywords, which were tuned on the same reviews.
- Changing several thresholds together.
- Accuracy. This shows how stable the outcomes are, not whether they are right.

## Next step

Hand-label a sample of reviews without looking at the results, then report how many of the decided ones agree with the matcher. This is gap G3 in [gaps_analysis.md](gaps_analysis.md). Not done yet. Real validation needs reviewer corrections on reviews the rules were not tuned on.

## Rerun

From the project root, with the two CSVs in `data/`:

```python
import sys; sys.path.insert(0, "python")
import matcher, decision

def outcomes():
    rows = matcher.result_rows(matcher.load_reviews(), matcher.load_jobs())
    return {r["review_id"]: (r["outcome"], r["confidence"], r["job_id"]) for r in rows}

base = outcomes()
for name, values in [("NO_MATCH_FLOOR", (30, 35, 45, 50)), ("REVIEW_MARGIN", (5, 9, 15, 20)),
                     ("HIGH_SCORE", (50, 55, 65, 70)), ("HIGH_MARGIN", (20, 25, 35, 40))]:
    default = getattr(decision, name)
    for value in values:
        setattr(decision, name, value)
        new = outcomes()
        print(name, value, [(k, base[k], new[k]) for k in base if base[k] != new[k]])
    setattr(decision, name, default)
```
