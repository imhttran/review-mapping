package review.io;

import review.Check;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static review.Check.check;

/** Tests for CsvUtil: writing a CSV line and reading a CSV file. */
public final class CsvUtilTest {
    private CsvUtilTest() {}

    public static void main(String[] args) throws Exception {
        csvLineChecks();
        readCsvChecks();
        Check.finish();
    }

    static void csvLineChecks() {
        check(CsvUtil.csvLine(List.of("a", "b")).equals("a,b\r\n"), "plain fields are not quoted, line ends CRLF");
        check(CsvUtil.csvLine(List.of("a,b", "say \"hi\"", "x\ny")).equals("\"a,b\",\"say \"\"hi\"\"\",\"x\ny\"\r\n"),
                "comma, quote and newline fields are quoted, quotes doubled");
        check(CsvUtil.csvLine(List.of("", "")).equals(",\r\n"), "empty fields stay empty");
    }

    static void readCsvChecks() throws Exception {
        Path p = Files.createTempFile("csv-check", ".csv");
        // BOM, a quoted comma, an escaped quote with a line break, a blank line, a short row, and an extra value.
        Files.writeString(p, "﻿id,name,note\r\n1,\"Smith, J\",\"say \"\"hi\"\"\nnext\"\r\n\r\n2,Bob\r\n3,Al,extra,more\r\n");
        List<Map<String, String>> rows = CsvUtil.readCsv(p);
        check(rows.size() == 3, "blank line is skipped, leaving 3 data rows (got " + rows.size() + ")");
        check(rows.get(0).containsKey("id"), "byte order mark is stripped from the first header");
        check(rows.get(0).get("name").equals("Smith, J"), "quoted comma stays in the field");
        check(rows.get(0).get("note").equals("say \"hi\"\nnext"), "escaped quote and line break stay in the field");
        check(rows.get(1).get("note").isEmpty(), "short row fills missing columns with empty");
        check(rows.get(2).get("note").equals("extra") && rows.get(2).size() == 3, "values past the header are dropped");
        check(CsvUtil.readCsv(Files.writeString(Files.createTempFile("csv-empty", ".csv"), "")).isEmpty(),
                "empty file has no rows");
    }
}
