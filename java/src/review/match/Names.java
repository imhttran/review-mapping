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

    private static final Pattern COMBINING = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    /** Tokens after normalizing, the Jr/Sr marker (or null), and the first token before the nickname map. */
    record Norm(List<String> tokens, String generation, String rawFirst) {}

    /** Result of a name comparison: a level (exact, close, partial, none) and the reason. */
    public record Match(String level, String reason) {}

    static Norm normalize(String name) {
        String s = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFKD);
        s = COMBINING.matcher(s).replaceAll("").toLowerCase(Locale.ROOT).replace("'", "").replace("’", "");
        List<String> tokens = new ArrayList<>();
        for (String t : NON_ALNUM.split(s)) {
            if (!t.isEmpty()) tokens.add(t);
        }
        tokens.removeIf(BUSINESS_SUFFIXES::contains);
        String generation = tokens.stream().filter(GENERATIONS::contains).findFirst().orElse(null);
        tokens.removeIf(GENERATIONS::contains);
        if (tokens.size() >= 3) { // a middle initial; with two tokens a letter is an initial, so keep it
            int n = tokens.size();
            List<String> kept = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                String t = tokens.get(i);
                if (!(t.length() == 1 && i > 0 && i < n - 1)) kept.add(t);
            }
            tokens = kept;
        }
        String rawFirst = tokens.isEmpty() ? "" : tokens.get(0);
        if (!tokens.isEmpty()) tokens.set(0, NICKNAMES.getOrDefault(tokens.get(0), tokens.get(0)));
        return new Norm(tokens, generation, rawFirst);
    }

    static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int[] cur = new int[b.length() + 1];
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) != b.charAt(j - 1) ? 1 : 0;
                cur[j] = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + cost);
            }
            prev = cur;
        }
        return prev[b.length()];
    }

    /** Compare a review author to a job customer. The first rule that fires wins. */
    public static Match nameMatch(String reviewName, String jobName) {
        Norm rn = normalize(reviewName);
        Norm jn = normalize(jobName);
        List<String> r = rn.tokens();
        List<String> j = jn.tokens();
        if (r.isEmpty() || j.isEmpty()) return new Match("none", "empty name");

        // 4. Same tokens.
        if (r.equals(j)) {
            if (!Objects.equals(rn.generation(), jn.generation())) return new Match("close", "Jr/Sr differs");
            return new Match("exact", rn.rawFirst().equals(jn.rawFirst()) ? "same name" : "nickname");
        }
        // 5. Same tokens, different order.
        if (r.stream().sorted().toList().equals(j.stream().sorted().toList())) {
            return Objects.equals(rn.generation(), jn.generation())
                    ? new Match("exact", "swapped order")
                    : new Match("none", "swapped order, Jr/Sr differs");
        }
        // A Jr/Sr mismatch rules out every weaker match below.
        if (!Objects.equals(rn.generation(), jn.generation())) return new Match("none", "Jr/Sr differs");

        // 6. One token, or an initial, on the review side.
        if (r.size() == 1) {
            if (r.get(0).equals(j.get(0)) || r.get(0).equals(j.get(j.size() - 1))) {
                return new Match("partial", "first or last name only");
            }
            return new Match("none", "single name does not match");
        }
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
        // 7. One name's tokens are a proper subset of the other's.
        if (j.size() >= 2 && (properSubset(r, j) || properSubset(j, r))) {
            return new Match("close", "extra name token");
        }
        // 8. Typo in the first name or surname. Limit: edit allowances are a guess tuned on 40 reviews.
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
