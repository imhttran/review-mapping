package review.match;

import review.model.Job;
import review.model.Review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Filters that run before scoring, in two parts:
 * <ol>
 *   <li>{@link #junkReason}: a review that is test data, a placeholder author, dated in the future, or about a
 *       service we don't offer gets no match at all. The reason is reported in no_match.csv.</li>
 *   <li>{@link #eligibleJobs}: a job that started after the review was posted cannot be the job it is about (PRD R3).</li>
 * </ol>
 * Same rules as python/filters.py.
 */
final class Filters {
    // Limit: these lists are small and tuned to the 40-review sample. They err toward missing junk, because a
    // wrongly junked review is dropped for good. Upgrade path: larger lists, or a classifier fit on reviewer corrections.
    /** Phrases that mark a review as test data. Matched case-insensitively, as whole words. */
    static final List<String> TEST_PHRASES = List.of("test review");
    /** Author names that are placeholders, after normalizing (for example "QA Test" or "John Doe"). */
    static final Set<String> PLACEHOLDER_AUTHORS = Set.of("qa test", "john doe");
    /** Services we don't offer, as whole words. A review that names one of these (and no offered service) is junk. */
    static final List<String> OTHER_SERVICES = List.of(
            "paint", "painter", "painters", "painted", "painting",
            "landscape", "landscaping", "landscaper", "landscapers", "lawn", "pest", "fence", "pool");
    /**
     * Word stems for services we do offer. A hit here stops the "service not offered" rule, so a remodel review
     * that mentions painting is kept. A false hit only means a missed junk review.
     */
    static final List<String> OFFERED_WORDS = List.of("plumb", "hvac", "electric", "roof", "remodel", "bathroom", "kitchen");
    private static final Pattern TEST_PATTERN = wordPattern(TEST_PHRASES);
    private static final Pattern OTHER_SERVICE_PATTERN = wordPattern(OTHER_SERVICES);
    // Stems, not whole words: no trailing \b, so "plumb" also matches "plumbing" and "electric" matches "electrician".
    private static final Pattern OFFERED_PATTERN = Pattern.compile("\\b(?:" + String.join("|", OFFERED_WORDS) + ")");

    /**
     * Builds one regex that matches any of the words as a whole word. Each word is quoted with
     * {@link Pattern#quote} so characters like "." are taken literally.
     */
    static Pattern wordPattern(List<String> words) {
        List<String> quoted = new ArrayList<>();
        for (String w : words) quoted.add(Pattern.quote(w));
        return Pattern.compile("\\b(?:" + String.join("|", quoted) + ")\\b");
    }

    /**
     * Why a review should not be matched to any job, or null if it is a real review. The rules run in order and
     * the first one that fires wins, so a test review that also has a placeholder name is reported as a test review.
     */
    static String junkReason(Review review, Instant now) {
        String text = review.text().toLowerCase(Locale.ROOT);
        // 1. Test data: the phrase "test review" appears in the text.
        if (TEST_PATTERN.matcher(text).find()) return "test review";
        // 2. Placeholder author. Generation (Jr/Sr) is checked so a real "John Doe Jr" is not junked.
        // String.join rebuilds the normalized name without business suffixes, so "QA Test Inc" still matches.
        Names.Norm n = Names.normalize(review.author());
        if (n.generation() == null && PLACEHOLDER_AUTHORS.contains(String.join(" ", n.tokens()))) {
            return "placeholder author";
        }
        // 3. Dated after "now". A review cannot be posted in the future, so the timestamp is wrong or the row is junk.
        if (review.postedAt() != null && review.postedAt().isAfter(now)) return "posted in the future";
        // 4. Names a service we don't offer ("painting") and no service we do offer ("plumbing", "hvac", ...).
        if (OTHER_SERVICE_PATTERN.matcher(text).find() && !OFFERED_PATTERN.matcher(text).find()) {
            return "service not offered";
        }
        return null;
    }

    /**
     * Jobs that the review could be about: drop jobs that started after the review was posted (PRD R3).
     * A missing time on either side can't be compared, so that job stays a candidate. A plain-date start is
     * midnight UTC, so a review posted the same day is never ruled out by it.
     */
    static List<Job> eligibleJobs(Review review, List<Job> jobs) {
        List<Job> eligible = new ArrayList<>();
        Instant posted = review.postedAt();
        for (Job job : jobs) {
            Instant start = job.startedAt();
            if (posted == null || start == null || !start.isAfter(posted)) eligible.add(job);
        }
        return eligible;
    }
}
