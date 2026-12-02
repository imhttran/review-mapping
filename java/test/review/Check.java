package review;

/** Shared assertion helper for the Java checks: counts checks, prints failures, exits 1 on any failure. */
public final class Check {
    private static int failures = 0;
    private static int checks = 0;

    private Check() {}

    public static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL: " + message);
        }
    }

    /** Print the result of the run and exit with status 1 if any check failed. */
    public static void finish() {
        if (failures > 0) {
            System.out.println(failures + " of " + checks + " checks failed");
            System.exit(1);
        }
        System.out.println("OK: " + checks + " checks");
    }
}
