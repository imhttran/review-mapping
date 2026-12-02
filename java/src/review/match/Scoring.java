package review.match;

import review.model.Candidate;
import review.model.Job;
import review.model.Reason;
import review.model.Review;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Scores each job a review could be about. Ranks candidates only; it never picks an outcome (that is {@link Decision}).
 * Each signal adds points and a human-readable reason, and a candidate's score is the sum of its reasons' points.
 * The signals, in the order they are checked:
 * <ul>
 *   <li><b>identity</b>: the author's name matches the customer (name), the email local part matches, or the review
 *       names a relative who is the customer. Only the best of these counts; a job with no identity is not a candidate.</li>
 *   <li><b>click</b>: how long before the review the customer clicked the review link (more recent = more points).</li>
 *   <li><b>request</b>: the review request was sent shortly before the review, and no click (weak evidence).</li>
 *   <li><b>recent</b>: the job started within the last 30 days.</li>
 *   <li><b>service</b>: the review text names a service, and it matches (or contradicts) the job's service type.</li>
 *   <li><b>crew</b>: the review names the crew member on the job.</li>
 * </ul>
 * Same weights and rules as python/scoring.py.
 */
final class Scoring {
    // Limit: the weights, click tiers and service map are tuned on the 40-review sample with no labels, so they may
    // be overfit. Upgrade path: tune them from reviewer corrections.
    /** Identity points by name match level: exact 40, close 30, partial 15. */
    static final Map<String, Integer> NAME_POINTS = Map.of("exact", 40, "close", 30, "partial", 15);
    /** Points for the author's email local part matching the customer's email (only when no name matched). */
    static final int EMAIL_POINTS = 30;
    /** Points for "my husband Carlos" style text naming a relative who is the customer. */
    static final int RELATIVE_POINTS = 20;
    /** Click tiers as {hours before the review, points}, checked in order; the first tier at or above the gap wins. */
    static final int[][] CLICK_TIERS = {{1, 40}, {6, 30}, {48, 20}, {168, 10}};
    /** Points for a request sent within {@link #REQUEST_WINDOW_HOURS} of the review when the customer did not click. */
    static final int REQUEST_POINTS = 10;
    static final int REQUEST_WINDOW_HOURS = 72;
    /** Negative points when the review was posted before the request was even sent. */
    static final int BEFORE_REQUEST_POINTS = -20;
    static final int RECENT_POINTS = 5;
    static final int RECENT_DAYS = 30;
    static final String CLICK_AFTER_REVIEW = "link clicked after the review";
    /** Service points: the text matches the job's service, or points to a different one. */
    static final int SERVICE_MATCH_POINTS = 20;
    static final int SERVICE_MISMATCH_POINTS = -30;
    static final int CREW_POINTS = 10;

    /**
     * Service keywords per service type. Each pattern is a regex run on the lowercased text. A stem with no
     * trailing \b matches at a word start, so "electricity" also hits "electric": a known false positive.
     */
    static final Map<String, Pattern> SERVICE_PATTERNS = Map.of(
            "HVAC", Pattern.compile("\\b(?:hvac|furnace|heat ?wave|air condition|thermostat)|\\bac\\b|\\ba/c\\b"),
            "plumbing", Pattern.compile("\\b(?:plumb|leak|sink|pipe|water heater|drain|toilet|faucet)"),
            "electrical", Pattern.compile("\\b(?:electric|panel|wiring|rewir|breaker|outlet)"),
            "roofing", Pattern.compile("\\b(?:roof|shingle)"),
            "bathroom remodel", Pattern.compile("\\bbathroom"),
            "kitchen remodel", Pattern.compile("\\bkitchen"));
    /**
     * "remodel" and "reno" name no room, so they count for both remodel types, but only when the text names neither
     * bathroom nor kitchen (see {@link #servicesIn}).
     */
    static final Pattern GENERIC_REMODEL = Pattern.compile("\\b(?:remodel|reno)");
    static final Set<String> REMODELS = Set.of("bathroom remodel", "kitchen remodel");
    /**
     * Finds "my husband Carlos" style text. Group 1 is the name after the relation word; the (?i:...) makes only the
     * relation words case-insensitive, so the name must start with a capital letter.
     */
    static final Pattern RELATIVE_RE = Pattern.compile(
            "\\b(?i:my (?:husband|wife|son|daughter|mother|father|mom|dad|brother|sister|neighbor|friend|tenant|boss))"
            + "\\s+([A-Z][a-z]+)");

    private Scoring() {}

    /**
     * Seconds from earlier to later, with fractions of a second. Matches Python's timedelta.total_seconds(), so the
     * reason text that uses these numbers is the same as in Python.
     */
    static double seconds(Instant later, Instant earlier) {
        Duration d = Duration.between(earlier, later);
        return d.getSeconds() + d.getNano() / 1e9;
    }

    /** Hours from earlier to later, as a decimal (seconds / 3600). */
    static double hours(Instant later, Instant earlier) {
        return seconds(later, earlier) / 3600.0;
    }

    /**
     * Formats to one decimal place like Python's "%.1f". The double is converted exactly with new BigDecimal(x),
     * then rounded half to even, so the same value prints the same way in both languages.
     */
    static String fmt1(double x) {
        return new BigDecimal(x).setScale(1, RoundingMode.HALF_EVEN).toPlainString();
    }

    /** Formats to a whole number like Python's "%.0f"; same exact-value, half-to-even rounding as {@link #fmt1}. */
    static String fmt0(double x) {
        return new BigDecimal(x).setScale(0, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * The service types a review text points to, from {@link #SERVICE_PATTERNS}. A generic remodel word adds both
     * remodel types, but only if the text did not already name bathroom or kitchen.
     */
    static Set<String> servicesIn(String text) {
        String low = text.toLowerCase(Locale.ROOT);
        Set<String> found = new HashSet<>();
        for (Map.Entry<String, Pattern> e : SERVICE_PATTERNS.entrySet()) {
            if (e.getValue().matcher(low).find()) found.add(e.getKey());
        }
        if (GENERIC_REMODEL.matcher(low).find() && Collections.disjoint(found, REMODELS)) found.addAll(REMODELS);
        return found;
    }

    private static String firstName(String name) {
        List<String> tokens = Names.normalize(name).tokens();
        return tokens.isEmpty() ? null : tokens.get(0);
    }

    /**
     * Keys a customer's email local part might look like, built from the author's name: "lisastevens" and "lstevens"
     * for "Lisa Stevens". Needs a full first and last name, so a single name gives no keys.
     */
    static Set<String> emailKeys(String author) {
        Names.Norm n = Names.normalize(author);
        List<String> tokens = n.tokens();
        String raw = n.rawFirst();
        if (tokens.size() < 2 || raw.length() < 2 || tokens.get(tokens.size() - 1).length() < 2) return Set.of();
        String last = tokens.get(tokens.size() - 1);
        return Set.of(raw + last, raw.charAt(0) + last);
    }

    /**
     * The best identity signal for "is this job about this author", or null if there is none. It is one reason, not a
     * sum: the name match is taken first; the email is used only when no name matched; the relative only replaces a
     * weaker match (for example a partial name at 15, since 20 is more than 15 but less than a close name at 30).
     */
    static Reason identity(String author, Job job, Set<String> emailKeys, String relative) {
        Reason best = null;
        Names.Match m = Names.nameMatch(author, job.customerName());
        if (!m.level().equals("none")) {
            best = new Reason("identity", NAME_POINTS.get(m.level()), "name " + m.level() + " (" + m.reason() + ")");
        }
        // The email local part, with digits and punctuation removed: "s.johnson42@x.com" -> "sjohnson".
        String email = job.customerEmail() == null ? "" : job.customerEmail();
        String local = email.split("@", -1)[0].toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        // A partial name never has an email key and a close name ties at 30, so email only counts
        // when no name matched.
        if (!local.isEmpty() && emailKeys.contains(local) && best == null) {
            best = new Reason("identity", EMAIL_POINTS, "email local part matches the author");
        }
        // The relative's first name must equal the customer's first name (after nickname mapping, so "Bob" = "Robert").
        if (relative != null) {
            String rf = firstName(relative);
            if (rf != null && rf.equals(firstName(job.customerName()))
                    && (best == null || RELATIVE_POINTS > best.points())) {
                best = new Reason("identity", RELATIVE_POINTS, "text names a relative called " + relative);
            }
        }
        return best;
    }

    /**
     * Click, request and recency signals for a review posted at {@code posted}. Each can add one reason:
     * <ul>
     *   <li>click: 0 points if the click came after the review; otherwise the first tier whose limit covers the gap.</li>
     *   <li>request: negative if the review came before the request; otherwise a small bonus when the request
     *       was within 72 hours and there was no click (a click already gives the stronger click signal).</li>
     *   <li>recent: a small bonus if the job started within 30 days before the review.</li>
     * </ul>
     */
    static List<Reason> timing(Instant posted, Job job) {
        List<Reason> out = new ArrayList<>();
        Instant click = job.clickedAt();
        Instant requested = job.requestedAt();
        Instant started = job.startedAt();
        if (click != null) {
            double h = hours(posted, click);
            if (h < 0) {
                out.add(new Reason("click", 0, CLICK_AFTER_REVIEW));
            } else {
                for (int[] tier : CLICK_TIERS) {
                    if (h <= tier[0]) {
                        out.add(new Reason("click", tier[1], "link clicked " + fmt1(h) + "h before the review"));
                        break;
                    }
                }
            }
        }
        if (requested != null) {
            double h = hours(posted, requested);
            if (h < 0) {
                out.add(new Reason("request", BEFORE_REQUEST_POINTS, "review posted before the request was sent"));
            } else if (click == null && h <= REQUEST_WINDOW_HOURS) {
                out.add(new Reason("request", REQUEST_POINTS, "request sent " + fmt0(h) + "h before, no click"));
            }
        }
        // Jobs that started after the review were already ruled out by eligibleJobs.
        if (started != null && seconds(posted, started) <= RECENT_DAYS * 86400.0) {
            out.add(new Reason("recent", RECENT_POINTS, "job started within " + RECENT_DAYS + " days"));
        }
        return out;
    }

    /**
     * Ranks the jobs a review could be about. Jobs that started after the review are dropped first ({@link Filters}).
     * A job with no identity signal is not a candidate at all. Every other job gets its reasons added up into a score.
     * The result is sorted by score, highest first, with ties broken by job id so the output is stable.
     */
    static List<Candidate> scoreCandidates(Review review, List<Job> jobs) {
        List<Job> eligible = Filters.eligibleJobs(review, jobs);
        String text = review.text();
        String low = text.toLowerCase(Locale.ROOT);
        Instant posted = review.postedAt();
        String author = review.author();
        // These depend only on the review, so they are computed once here, not once per job.
        Set<String> emailKeys = emailKeys(author);
        Matcher rm = RELATIVE_RE.matcher(text);
        String relative = rm.find() ? rm.group(1) : null;
        Set<String> services = servicesIn(text);

        List<Candidate> out = new ArrayList<>();
        for (Job job : eligible) {
            Reason id = identity(author, job, emailKeys, relative);
            if (id == null) continue;
            List<Reason> reasons = new ArrayList<>();
            reasons.add(id);
            if (posted != null) reasons.addAll(timing(posted, job));
            // Service: if the text names any service, a match adds points and a contradiction takes them away.
            if (!services.isEmpty()) {
                if (services.contains(job.serviceType())) {
                    reasons.add(new Reason("service", SERVICE_MATCH_POINTS, "text matches " + job.serviceType()));
                } else {
                    reasons.add(new Reason("service", SERVICE_MISMATCH_POINTS,
                            "text points to " + String.join("/", new TreeSet<>(services)) + ", job is " + job.serviceType()));
                }
            }
            String crew = job.crew() == null ? "" : job.crew().strip();
            if (!crew.isEmpty() && Filters.wordPattern(List.of(crew.toLowerCase(Locale.ROOT))).matcher(low).find()) {
                reasons.add(new Reason("crew", CREW_POINTS, "crew member " + crew + " named"));
            }
            int score = reasons.stream().mapToInt(Reason::points).sum();
            out.add(new Candidate(job.jobId(), score, reasons));
        }
        out.sort(Comparator.comparingInt(Candidate::score).reversed().thenComparing(Candidate::jobId));
        return out;
    }
}
