package review;

import review.Main;
import review.io.Loader;
import review.match.Names;
import review.model.Job;
import review.model.Review;
import review.report.ResultRows;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tests for the Java port, run from the project root:
 *   javac -d java/out $(find java/src java/test -name '*.java')
 *   java -cp java/out review.MatcherTest
 *
 * The first group checks behavior that does not depend on the sample. The second group pins the
 * 40-review sample (the same kind of check as [sample-specific] in python/test_matcher.py).
 */
public final class MatcherTest {
    private static int failures = 0;
    private static int checks = 0;

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + message);
        }
    }

    public static void main(String[] args) throws Exception {
        nameChecks();
        sampleChecks();
        if (failures > 0) {
            System.out.println(failures + " of " + checks + " checks failed");
            System.exit(1);
        }
        System.out.println("OK: " + checks + " checks");
    }

    private static void nameChecks() {
        check(Names.nameMatch("José Hernández", "Jose Hernandez").level().equals("exact"), "accents are ignored");
        check(Names.nameMatch("Bob Miller", "Robert Miller").reason().equals("nickname"), "Bob matches Robert");
        check(Names.nameMatch("Lisa O’Connor", "Lisa OConnor").level().equals("exact"), "curly apostrophe");
        check(Names.nameMatch("ACME Industries Inc", "ACME Industries").level().equals("exact"), "business suffix dropped");
        check(Names.nameMatch("Jenifer Walsh", "Jennifer Walsh").level().equals("close"), "one-letter typo is close");
        check(Names.nameMatch("J. Anderson", "James Anderson").level().equals("partial"), "initial is partial");
        check(Names.nameMatch("Yamamoto Henry", "Henry Yamamoto").reason().equals("swapped order"), "swapped order");
        check(Names.nameMatch("Acme Co", "Acme").level().equals("none"), "co is a name token, not a suffix");
        check(Names.nameMatch("John Smith Jr", "John Smith").level().equals("close"), "Jr is not dropped");
    }

    private static void sampleChecks() throws Exception {
        Path data = Path.of("data");
        Path committed = Path.of("docs/findings");
        // Write to a temp folder, then compare bytes with the Python output (make testJava runs python3 python/matcher.py first).
        Path tmp = Files.createTempDirectory("matcher-check");
        String summary = Main.run(data, tmp, Instant.now());
        check(java.util.Arrays.equals(Files.readAllBytes(tmp.resolve("results-j.csv")), Files.readAllBytes(committed.resolve("results.csv"))),
                "results-j.csv differs from docs/findings/results.csv (Python's output; run python3 python/matcher.py first)");
        check(java.util.Arrays.equals(Files.readAllBytes(tmp.resolve("no_match.csv")), Files.readAllBytes(committed.resolve("no_match.csv"))),
                "no_match.csv differs from docs/findings/no_match.csv");
        check(summary.equals("19 matched (high), 12 matched (medium), 5 needs review, 4 no match"), "summary is " + summary);

        List<Job> jobs = Loader.loadJobs(data);
        List<Review> reviews = Loader.loadReviews(data);
        Map<String, ResultRows.Row> rows = new HashMap<>();
        for (ResultRows.Row r : ResultRows.build(reviews, jobs, Instant.now())) rows.put(r.reviewId(), r);

        check(rows.get("R14").jobId().equals("J014") && rows.get("R14").confidence().equals("high"), "R14 is high on J014");
        check(rows.get("R18").outcome().equals("needs review") && rows.get("R18").runnerUp().equals("J019"),
                "R18 is needs review: J018 and J019 are too close");
        check(rows.get("R25").confidence().equals("medium") && rows.get("R25").reasons().contains("too old to count"),
                "R25 is medium: its click is older than 7 days");
        check(rows.get("R03").reasons().contains("shared job: also matched by R07"), "R03 flags the shared job");
        check(rows.get("R07").reasons().contains("shared job: also matched by R03"), "R07 flags the shared job");
        check(rows.get("R10").jobId().equals("J010") && rows.get("R10").confidence().equals("medium"), "R10 is medium on J010");
        check(rows.get("R37").jobId().equals("J035"), "R37 matches Lisa O'Connor (J035)");
        check(rows.get("R33").confidence().equals("high"), "R33 is high (business suffix, weak timing)");
        check(rows.get("R28").outcome().equals("no match") && rows.get("R28").reasons().equals("test review"), "R28 is test data");
        check(rows.get("R30").reasons().equals("service not offered"), "R30 is a painting review");
        check(rows.get("R01").customerId().equals("555-0101") && rows.get("R14").customerId().equals("555-0101"),
                "Sarah Johnson and Sarah Chen share customer 555-0101");
    }
}
