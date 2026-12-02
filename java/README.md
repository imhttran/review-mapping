# Java port of the matcher

A straight port of `python/` for comparison. Same rules, same outputs: the checks compare the Java `results-j.csv` and `no_match.csv` byte for byte with `docs/findings/results.csv` and `no_match.csv` (`make testJava` regenerates them first). Java standard library only, no build tool.

Run from the project root (needs JDK 17 or later):

```
javac -d java/out $(find java/src java/test -name '*.java')
java -cp java/out review.Main                 # writes docs/findings/results-j.csv and no_match.csv
java -cp java/out review.MatcherChecks        # prints OK: N checks
```

Layout: `match/` has one file per phase (`Names`, `Filters`, `Scoring`, `Decision`), `model/` has the records (`Job`, `Review`, `Reason`, `Candidate`), `io/` has the readers (`Loader`, `Timestamps`, `CsvUtil`), `report/` has the output (`ResultRows` for the rows and `customer_id`, `ResultWriter` for the files), and `Main` is the entry point that runs them in order.
