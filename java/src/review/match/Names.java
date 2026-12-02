package review.match;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** Name comparison: normalize a name, then compare a review author to a job customer. */
public final class Names {
    // Small and visible on purpose. Applied to the first name only.
    static final Map<String, String> NICKNAMES = Map.ofEntries(
            Map.entry("bob", "robert"), Map.entry("tom", "thomas"), Map.entry("mike", "michael"),
            Map.entry("bill", "william"), Map.entry("jim", "james"), Map.entry("jen", "jennifer"),
            Map.entry("dave", "david"), Map.entry("dan", "daniel"), Map.entry("chris", "christopher"),
            Map.entry("liz", "elizabeth"), Map.entry("joe", "joseph"), Map.entry("steve", "stephen"));
    static final Set<String> BUSINESS_SUFFIXES = Set.of("inc", "llc", "ltd", "corp");
    static final Set<String> GENERATIONS = Set.of("jr", "sr");

    // Unicode combining marks (the accent left behind after NFKD: "é" -> "e" + U+0301). Removed to keep the base letter.
    private static final Pattern COMBINING = Pattern.compile("\\p{M}+");
    // Any run of characters that is not a-z or 0-9: spaces, hyphens, punctuation, and letters NFKD does not split
    // (so "ø" or non-Latin letters act as separators). normalize() uses it to split a name into tokens.
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    /** Tokens after normalizing, the Jr/Sr marker (or null), and the first token before the nickname map. */
    record Norm(List<String> tokens, String generation, String rawFirst) {}

    /** Result of a name comparison: a level (exact, close, partial, none) and the reason. */
    public record Match(String level, String reason) {}

    /**
     * Turns a raw name into comparable tokens, e.g. "José Hernández-Ruiz Jr." becomes [jose, hernandez, ruiz]
     * with generation "jr". A null name is treated as empty. Same rules as names.py normalize.
     */
    static Norm normalize(String name) {
        // Accents: decompose (é -> e + combining accent), then drop the combining marks.
        String s = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFKD);
        // Lowercase; drop apostrophes so O'Connor and OConnor match. Hyphens are handled by the split below.
        s = COMBINING.matcher(s).replaceAll("").toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
        // Split on anything that is not a-z or 0-9, so hyphens and punctuation become word breaks.
        List<String> tokens = new ArrayList<>();
        for (String t : NON_ALNUM.split(s)) {
            if (!t.isEmpty()) tokens.add(t);
        }
        // Business suffixes ("Inc") carry no identity, so drop them.
        tokens.removeIf(BUSINESS_SUFFIXES::contains);
        // Pull out the Jr/Sr marker and keep it separately, so it can be compared on its own.
        String generation = tokens.stream().filter(GENERATIONS::contains).findFirst().orElse(null);
        tokens.removeIf(GENERATIONS::contains);
        // Drop a single-letter middle initial ("John A Smith"). With only two tokens a letter is kept,
        // because it is probably the first initial ("J Smith") and not something to throw away.
        if (tokens.size() >= 3) {
            int n = tokens.size();
            List<String> kept = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                String t = tokens.get(i);
                if (!(t.length() == 1 && i > 0 && i < n - 1)) kept.add(t);
            }
            tokens = kept;
        }
        // Keep the first name as typed (rawFirst, used for initial checks), then map a nickname to its full form.
        String rawFirst = tokens.isEmpty() ? "" : tokens.get(0);
        if (!tokens.isEmpty()) tokens.set(0, NICKNAMES.getOrDefault(tokens.get(0), tokens.get(0)));
        return new Norm(tokens, generation, rawFirst);
    }

    /**
     * Edit distance: how many single-letter inserts, deletes or substitutions turn a into b.
     * Used for typos in nameMatch ("Jenifer" vs "Jennifer" is 1, so it is a "close" match).
     * Same as names.py levenshtein.
     */
    static int levenshtein(String a, String b) {
        // Dynamic programming over prefixes: prev[j] is the distance between a's first i-1 chars and b's first j.
        // Only one row is kept at a time, so memory is O(b.length()).
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j; // row for an empty a: j inserts
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i; // column for an empty b: i deletes
            for (int j = 1; j <= b.length(); j++) {
                // Cheapest of: delete a[i-1] (prev[j]+1), insert b[j-1] (cur[j-1]+1), or substitute (free if equal).
                int cost = a.charAt(i - 1) != b.charAt(j - 1) ? 1 : 0;
                cur[j] = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
            }
            prev = cur;
        }
        return prev[b.length()];
    }

    /**
     * Compares a review author to a job customer and returns a level (exact, close, partial or none) with a reason.
     * It never picks a job. The rules are checked in order and the first one that fires wins. The step numbers
     * match the comments in names.py name_match, which has the same rules.
     */
    public static Match nameMatch(String reviewName, String jobName) {
        Norm rn = normalize(reviewName);
        Norm jn = normalize(jobName);
        List<String> r = rn.tokens();
        List<String> j = jn.tokens();
        if (r.isEmpty() || j.isEmpty()) return new Match("none", "empty name");

        // 4. Same tokens after normalizing. "exact" if the first names were typed the same, "nickname" if one was a nickname.
        if (r.equals(j)) {
            if (!Objects.equals(rn.generation(), jn.generation())) return new Match("close", "Jr/Sr differs");
            return new Match("exact", rn.rawFirst().equals(jn.rawFirst()) ? "same name" : "nickname");
        }
        // 5. Same tokens in a different order ("Yamamoto Henry" vs "Henry Yamamoto"). Exact unless the Jr/Sr differs.
        if (r.stream().sorted().toList().equals(j.stream().sorted().toList())) {
            return Objects.equals(rn.generation(), jn.generation())
                    ? new Match("exact", "swapped order")
                    : new Match("none", "swapped order, Jr/Sr differs");
        }
        // A Jr/Sr mismatch rules out every weaker match below, so stop here.
        if (!Objects.equals(rn.generation(), jn.generation())) return new Match("none", "Jr/Sr differs");

        // 6a. The review has one token ("Mike"): it must be the job's first or last name, otherwise it can't be trusted.
        if (r.size() == 1) {
            if (r.get(0).equals(j.get(0)) || r.get(0).equals(j.get(j.size() - 1))) {
                return new Match("partial", "first or last name only");
            }
            return new Match("none", "single name does not match");
        }
        // 6b. The review has two tokens and one is a single letter ("J. Anderson"). The letter must start the matching
        // job token, and the other token must be equal. The first name is also checked against rawFirst (before the
        // nickname mapping), so an initial "B" still matches a job first name "Bob", which normalizes to "robert".
        if (r.size() == 2 && (r.get(0).length() == 1 || r.get(1).length() == 1)) {
            if (j.size() == 2) {
                for (int i = 0; i < 2; i++) {
                    boolean firstOk = j.get(i).startsWith(r.get(i)) || (i == 0 && jn.rawFirst().startsWith(r.get(0)));
                    if (r.get(i).length() == 1 && firstOk && r.get(1 - i).equals(j.get(1 - i))) {
                        return new Match("partial", "initial");
                    }
                }
            }
            return new Match("none", "initial does not fit");
        }
        // 7. One side's tokens are a proper subset of the other's: an extra middle name or suffix on one side.
        if (j.size() >= 2 && (properSubset(r, j) || properSubset(j, r))) {
            return new Match("close", "extra name token");
        }
        // 8. Typo: same first letter, same middle tokens, and the first and last names each within a small edit distance.
        // Long names get more room (5+ letters: 1 edit on the first name; 6+ letters: 2 edits on the surname).
        // Limit: these allowances are a guess tuned on the 40-review sample.
        if (r.size() == j.size() && r.get(0).charAt(0) == j.get(0).charAt(0)
                && r.subList(1, r.size() - 1).equals(j.subList(1, j.size() - 1))) {
            int firstAllowed = Math.min(r.get(0).length(), j.get(0).length()) >= 5 ? 1 : 0;
            String rLast = r.get(r.size() - 1);
            String jLast = j.get(j.size() - 1);
            int lastAllowed = Math.min(rLast.length(), jLast.length()) >= 6 ? 2 : 1;
            if (levenshtein(r.get(0), j.get(0)) <= firstAllowed && levenshtein(rLast, jLast) <= lastAllowed) {
                return new Match("close", "typo");
            }
        }
        return new Match("none", "different name");
    }

    private static boolean properSubset(List<String> a, List<String> b) {
        Set<String> sa = new HashSet<>(a);
        Set<String> sb = new HashSet<>(b);
        return sb.containsAll(sa) && !sa.equals(sb);
    }
}
