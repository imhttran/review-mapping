package review.io;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Timestamp parsing for the CSV date columns. */
public final class Timestamps {
    private Timestamps() {}

    /** Parse a date (midnight UTC) or a UTC datetime. Blank becomes null. */
    public static Instant parse(String s) {
        String t = s == null ? "" : s.strip();
        if (t.isEmpty()) return null;
        if (t.contains("T")) return OffsetDateTime.parse(t).toInstant();
        return LocalDate.parse(t).atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
