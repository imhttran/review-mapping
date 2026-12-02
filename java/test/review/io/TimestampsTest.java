package review.io;

import review.Check;

import java.time.Instant;

import static review.Check.check;

/** Tests for Timestamps: date-only and UTC datetime parsing, and blank input. */
public final class TimestampsTest {
    private TimestampsTest() {}

    public static void main(String[] args) {
        Instant utc = Instant.parse("2026-06-02T14:30:00Z");
        check(Timestamps.parse("2026-05-28").equals(Instant.parse("2026-05-28T00:00:00Z")),
                "a date becomes midnight UTC");
        check(Timestamps.parse("2026-06-02T14:30:00Z").equals(utc), "a UTC datetime is parsed as-is");
        check(Timestamps.parse("2026-06-02T16:30:00+02:00").equals(utc), "an offset datetime is converted to UTC");
        check(Timestamps.parse("  2026-05-28  ").equals(Instant.parse("2026-05-28T00:00:00Z")),
                "surrounding spaces are stripped");
        check(Timestamps.parse("") == null, "blank becomes null");
        check(Timestamps.parse("   ") == null, "whitespace-only becomes null");
        check(Timestamps.parse(null) == null, "missing (null) becomes null");
        Check.finish();
    }
}
