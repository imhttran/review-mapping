package review.io;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** CSV reading and writing: a header-row reader and a line writer, both RFC 4180-style. */
public final class CsvUtil {
    private CsvUtil() {}

    /** One CSV line, quoting a field only when it has a comma, a quote or a line break (Python's default). */
    public static String csvLine(List<String> fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.size(); i++) {
            if (i > 0) sb.append(',');
            String f = fields.get(i);
            if (f.contains(",") || f.contains("\"") || f.contains("\n") || f.contains("\r")) {
                sb.append('"').append(f.replace("\"", "\"\"")).append('"');
            } else {
                sb.append(f);
            }
        }
        return sb.append("\r\n").toString();
    }

    /**
     * Read a CSV with a header row into maps, one map per data row, keyed by header name.
     * Handles quoted fields, escaped quotes ("") and line breaks inside quoted fields.
     * Short rows get "" for the missing columns; extra values past the header are dropped.
     */
    public static List<Map<String, String>> readCsv(Path path) throws IOException {
        String text = Files.readString(path, StandardCharsets.UTF_8);
        // Strip the UTF-8 byte order mark that some editors add at the start of the file.
        if (text.startsWith("﻿")) text = text.substring(1);
        text += "\n"; // ends the last row, so the loop needs no end-of-file case
        // Hand-rolled state machine: one pass over the characters, building fields and rows.
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false; // true while inside a "..." field, where commas and newlines are data
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    // "" inside a quoted field is one literal quote; skip the second character.
                    field.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false; // closing quote
                } else {
                    field.append(c);
                }
            } else if (c == '"') {
                quoted = true; // opening quote
            } else if (c == ',') {
                row.add(field.toString()); // comma ends the field
                field.setLength(0);
            } else if (c == '\n' || c == '\r') {
                // A line break ends the row. CRLF counts as one break, so skip the LF after a CR.
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                // Skip blank lines: only keep the row if it has any content.
                if (!row.isEmpty() || field.length() > 0) {
                    row.add(field.toString());
                    rows.add(row);
                }
                row = new ArrayList<>();
                field.setLength(0);
            } else {
                field.append(c);
            }
        }
        // Pair each data row with the header: the first row is the header, the rest are data.
        List<Map<String, String>> out = new ArrayList<>();
        if (rows.isEmpty()) return out;
        List<String> header = rows.get(0);
        for (List<String> values : rows.subList(1, rows.size())) {
            Map<String, String> map = new LinkedHashMap<>();
            for (int i = 0; i < header.size(); i++) {
                map.put(header.get(i), i < values.size() ? values.get(i) : "");
            }
            out.add(map);
        }
        return out;
    }
}
