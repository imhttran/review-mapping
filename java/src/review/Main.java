package review;

import review.io.Loader;
import review.report.ResultRows;
import review.report.ResultWriter;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;

/**
 * The review matcher entry point: load the two CSVs, decide every review, write results-j.csv and no_match.csv.
 *
 * Run from the project root: java -cp java/out review.Main [dataDir] [outDir]
 * (defaults: data and docs/findings)
 */
public final class Main {
    private Main() {}

    /** Load, match and write in one go. Returns the summary line. */
    public static String run(Path dataDir, Path outDir, Instant now) throws IOException {
        return ResultWriter.write(ResultRows.build(Loader.loadReviews(dataDir), Loader.loadJobs(dataDir), now), outDir);
    }

    public static void main(String[] args) throws IOException {
        Path dataDir = Path.of(args.length > 0 ? args[0] : "data");
        Path outDir = Path.of(args.length > 1 ? args[1] : "docs/findings");
        System.out.println("wrote results-j.csv: " + run(dataDir, outDir, Instant.now()));
    }
}
