package review.report;

import review.Check;
import review.io.CsvUtil;
import review.report.ResultRows.Row;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static review.Check.check;

/** Tests for ResultWriter: the two output files and the summary line. */
public final class ResultWriterTest {
    private ResultWriterTest() {}

    public static void main(String[] args) throws Exception {
        Row matched = new Row("R1", "Sarah Johnson", "matched", "high", "J1", "555-0101", "Sarah Johnson", "",
                "name exact | date ok", "name exact");
        Row none = new Row("R2", "Zed Quux", "no match", "", "", "", "", "", "no name match | no job", "no name match");
        Path out = Files.createTempDirectory("writer-check");

        String summary = ResultWriter.write(List.of(matched, none), out);
        check(summary.equals("1 matched (high), 1 no match"), "summary counts each outcome (got " + summary + ")");

        String results = Files.readString(out.resolve("results-j.csv"));
        check(results.equals(CsvUtil.csvLine(List.of("review_id", "author_name", "outcome", "confidence", "job_id",
                        "customer_id", "customer_name", "runner_up", "reasons"))
                + CsvUtil.csvLine(List.of("R1", "Sarah Johnson", "matched", "high", "J1", "555-0101", "Sarah Johnson", "",
                        "name exact | date ok"))
                + CsvUtil.csvLine(List.of("R2", "Zed Quux", "no match", "", "", "", "", "", "no name match | no job"))),
                "results-j.csv has the header and one line per row, CRLF endings");

        String noMatch = Files.readString(out.resolve("no_match.csv"));
        check(noMatch.equals(CsvUtil.csvLine(List.of("review_id", "author_name", "reason"))
                + CsvUtil.csvLine(List.of("R2", "Zed Quux", "no name match"))),
                "no_match.csv lists only the no-match rows, with the primary reason");
        check(Files.exists(out.resolve("results-j.csv")) && !Files.exists(out.resolve("results.csv")),
                "Java writes results-j.csv and never results.csv");
        Check.finish();
    }
}
