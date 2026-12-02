# Java port of the matcher

The matcher is also written in Java, under `java/`. It is a port of `python/`: the same rules and the same outputs. Use it to compare the two, or to show the matcher in a Java codebase. The Python version is the reference.

## How to run it

You need a JDK 17 or later. Nothing else: no build tool, no dependencies.

Run these from the project root:

```text
javac -d java/out $(find java/src java/test -name '*.java')
java -cp java/out review.Main
java -cp java/out review.MatcherTest
```

Or run `make testJava`, which compiles and runs every check below.

1. **Compile.** `javac` writes the `.class` files to `java/out/`, which is git-ignored.
2. **Match.** `review.Main` reads `data/jobs.csv` and `data/reviews.csv`, and writes `docs/findings/results-j.csv` and `docs/findings/no_match.csv`. It prints one summary line, for example `19 matched (high), 12 matched (medium), 5 needs review, 4 no match`.
3. **Test.** `review.MatcherTest` prints `OK: N checks` when everything passes. It exits with status 1 and prints each failing check otherwise.

To write the output somewhere else, pass the folders as arguments: `java -cp java/out review.Main <dataDir> <outDir>`.

Step 2 overwrites `results-j.csv` and `no_match.csv`. Java's `results-j.csv` must match the Python `results.csv` byte for byte, so the check fails if the two versions drift. `results.csv` is generated, not committed: `make testJava` runs `python3 python/matcher.py` first, so run that before the Java check by hand. `no_match.csv` is shared by both versions and is not renamed.

## How the code is laid out

Each file mirrors one part of the Python code:

| Java file | Python file | What it does |
| --- | --- | --- |
| `Names.java` | `names.py` | Normalizes names and compares a review author to a job customer |
| `Filters.java` | `filters.py` | Junk reviews, and jobs that started after the review |
| `Scoring.java` | `scoring.py` | Signals (name, email, relative, timing, service, crew) and the ranking |
| `Decision.java` | `decision.py` | Turns the scores into one outcome per review |
| `Main.java` | `matcher.py` (`main`) | Entry point: runs load, match and write, and reads the folder arguments |
| `io/Loader.java`, `io/Timestamps.java`, `io/CsvUtil.java` | `matcher.py` (loading) | Read `jobs.csv` and `reviews.csv`, parse dates, read and write CSV |
| `report/ResultRows.java` | `matcher.py` (`result_rows`) | Builds one row per review, the `customer_id` and the shared-job note |
| `report/ResultWriter.java` | `matcher.py` (`write_results`) | Writes `results-j.csv` and `no_match.csv`, and the summary line |
| `model/Job.java`, `model/Review.java`, `model/Reason.java`, `model/Candidate.java` | (dicts in Python) | Typed data passed between the phases |

The phase boundaries are the same, so you can read the Java next to the Python and find the same rule in each.

## Differences from the Python version

- **Types.** The Python code passes dictionaries. The Java code uses records, so a missing field is a compile error, not a `KeyError` at run time.
- **Numbers in text.** Reasons such as `link clicked 0.2h before the review` use the same rounding as Python's `%.1f`. The Java code rounds the exact binary value half to even, which is why the output matches byte for byte.
- **CSV.** Python's `csv` module is replaced by a small parser and writer in `Main.java`. The writer uses CRLF line endings and quotes only the fields that need it, to match the Python output.
- **Dates.** A date with no time becomes midnight UTC, as in Python.

## What the checks cover

`MatcherTest.java` has two groups:

1. **Name cases.** Accents, nicknames, curly apostrophes, business suffixes, typos, initials, swapped order, `co` as a name token, and `Jr`.
2. **The 40-review sample.** It compares the generated files with the Python output byte for byte (`no_match.csv` with the committed copy), and checks the decisions the writeup discusses: R14, R18, R25, R03/R07 (shared job), R10, R37, R33, R28, R30 and the shared customer `555-0101`.

The second group is the same kind of check as the `[sample-specific]` tests in `python/test_matcher.py`. It fails on other data by design.

The Java checks are a smaller set than the Python test file, so use the Python tests for the full set of boundary cases.
