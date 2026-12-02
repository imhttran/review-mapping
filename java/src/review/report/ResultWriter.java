package review.report;

import review.io.CsvUtil;
import review.report.ResultRows.Row;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Writes results-j.csv and no_match.csv (CRLF line endings, like Python's csv module) and summarizes the outcomes. */
public final class ResultWriter {
    static final List<String> RESULT_COLUMNS = List.of("review_id", "author_name", "outcome", "confidence",
            "job_id", "customer_id", "customer_name", "runner_up", "reasons");

    private ResultWriter() {}

    /** Writes both files into outDir and returns the summary line, e.g. "19 matched (high), 4 no match". */
    public static String write(List<Row> rows, Path outDir) throws IOException {
        StringBuilder results = new StringBuilder(CsvUtil.csvLine(RESULT_COLUMNS));
        StringBuilder noMatch = new StringBuilder(CsvUtil.csvLine(List.of("review_id", "author_name", "reason")));
        for (Row r : rows) {
            results.append(CsvUtil.csvLine(List.of(r.reviewId(), r.authorName(), r.outcome(), r.confidence(), r.jobId(),
                    r.customerId(), r.customerName(), r.runnerUp(), r.reasons())));
            if (r.outcome().equals("no match")) {
                noMatch.append(CsvUtil.csvLine(List.of(r.reviewId(), r.authorName(), r.primaryReason())));
            }
        }
        Files.createDirectories(outDir);
        Files.write(outDir.resolve("results-j.csv"), results.toString().getBytes(StandardCharsets.UTF_8));
        Files.write(outDir.resolve("no_match.csv"), noMatch.toString().getBytes(StandardCharsets.UTF_8));

        Map<String, Integer> counts = new TreeMap<>();
        for (Row r : rows) {
            String key = r.outcome().equals("matched") ? "matched (" + r.confidence() + ")" : r.outcome();
            counts.merge(key, 1, Integer::sum);
        }
        return counts.entrySet().stream().map(e -> e.getValue() + " " + e.getKey()).collect(Collectors.joining(", "));
    }
}
