package review.match;

import review.model.Job;
import review.model.Review;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Junk reviews, and jobs that started after the review was posted (ruled out). */
final class Filters {
    // Limit: these lists are small and tuned to the 40-review sample. They err toward missing junk.
    static final List<String> TEST_PHRASES = List.of("test review");
    static final Set<String> PLACEHOLDER_AUTHORS = Set.of("qa test", "john doe");
    // Services we don't offer, as whole words.
    static final List<String> OTHER_SERVICES = List.of(
            "paint", "painter", "painters", "painted", "painting",
            "landscape", "landscaping", "landscaper", "landscapers", "lawn", "pest", "fence", "pool");
    // Word stems for services we do offer; a hit stops the "service not offered" rule.
    static final List<String> OFFERED_WORDS = List.of("plumb", "hvac", "electric", "roof", "remodel", "bathroom", "kitchen");
    private static final Pattern TEST_PATTERN = wordPattern(TEST_PHRASES);
    private static final Pattern OTHER_SERVICE_PATTERN = wordPattern(OTHER_SERVICES);
    private static final Pattern OFFERED_PATTERN = Pattern.compile("\\b(?:" + String.join("|", OFFERED_WORDS) + ")");

    /** A pattern that matches any of the words as a whole word. */
    static Pattern wordPattern(List<String> words) {
        List<String> quoted = new ArrayList<>();
        for (String w : words) quoted.add(Pattern.quote(w));
        return Pattern.compile("\\b(?:" + String.join("|", quoted) + ")\\b");
    }

    /** Why a review should not be matched to any job, or null. The first rule that fires wins. */
    static String junkReason(Review review, Instant now) {
        String text = review.text().toLowerCase(Locale.ROOT);
        if (TEST_PATTERN.matcher(text).find()) return "test review";
        Names.Norm n = Names.normalize(review.author());
        if (n.generation() == null && PLACEHOLDER_AUTHORS.contains(String.join(" ", n.tokens()))) {
            return "placeholder author";
        }
        if (review.postedAt() != null && review.postedAt().isAfter(now)) return "posted in the future";
        if (OTHER_SERVICE_PATTERN.matcher(text).find() && !OFFERED_PATTERN.matcher(text).find()) {
            return "service not offered";
        }
        return null;
    }

    /** Jobs that the review could be about: drop jobs that started after the review was posted (PRD R3). */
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
