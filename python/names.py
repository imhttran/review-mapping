"""Name comparison: normalize a name, then compare a review author to a job customer.

Standard library only. name_match reports a level and a reason; it never picks a job.
"""
import re
import unicodedata


# Small and visible on purpose. Applied to the first name only.
NICKNAMES = {
    "bob": "robert", "tom": "thomas", "mike": "michael", "bill": "william",
    "jim": "james", "jen": "jennifer", "dave": "david", "dan": "daniel",
    "chris": "christopher", "liz": "elizabeth", "joe": "joseph", "steve": "stephen",
}
BUSINESS_SUFFIXES = {"inc", "llc", "ltd", "corp"}
GENERATIONS = {"jr", "sr"}

def levenshtein(a, b):
    """Edit distance: how many single-letter inserts, deletes or substitutions turn a into b.
    Used for typos in name_match ("Jenifer" vs "Jennifer" is 1, so it is a "close" match)."""
    # Dynamic programming over prefixes: prev[j] is the distance between a[:i-1] and b[:j].
    # Only one row is kept at a time, so memory is O(len(b)).
    prev = list(range(len(b) + 1))  # row for an empty a: j inserts
    for i, x in enumerate(a, 1):
        cur = [i]  # column for an empty b: i deletes
        for j, y in enumerate(b, 1):
            # Cheapest of: delete x (prev[j]+1), insert y (cur[-1]+1), or substitute (prev[j-1], free if x == y).
            cur.append(min(prev[j] + 1, cur[-1] + 1, prev[j - 1] + (x != y)))
        prev = cur
    return prev[-1]


def normalize(name):
    """-> (tokens, jr/sr flag or None, first token before nickname mapping)."""
    s = unicodedata.normalize("NFKD", name)
    s = "".join(c for c in s if not unicodedata.combining(c)).lower()
    s = s.replace("'", "").replace("’", "")
    tokens = re.sub(r"[^a-z0-9]+", " ", s).split()  # hyphens and punctuation become spaces
    tokens = [t for t in tokens if t not in BUSINESS_SUFFIXES]
    generation = next((t for t in tokens if t in GENERATIONS), None)
    tokens = [t for t in tokens if t not in GENERATIONS]
    if len(tokens) >= 3:  # middle initial; with two tokens a letter is an initial, so keep it
        tokens = [t for i, t in enumerate(tokens) if not (len(t) == 1 and 0 < i < len(tokens) - 1)]
    raw_first = tokens[0] if tokens else ""
    if tokens:
        tokens[0] = NICKNAMES.get(tokens[0], tokens[0])
    return tokens, generation, raw_first


def name_match(review_name, job_name):
    """Compare a review author to a job customer. -> (level, reason).

    Levels: exact, close, partial, none. The first rule that fires wins.
    """
    r, r_gen, r_raw = normalize(review_name)
    j, j_gen, j_raw = normalize(job_name)
    if not r or not j:
        return "none", "empty name"

    # 4. Same tokens.
    if r == j:
        if r_gen != j_gen:
            return "close", "Jr/Sr differs"
        return "exact", "nickname" if r_raw != j_raw else "same name"

    # 5. Same tokens, different order. Exact tokens only.
    if sorted(r) == sorted(j):
        return ("exact", "swapped order") if r_gen == j_gen else ("none", "swapped order, Jr/Sr differs")

    # A Jr/Sr mismatch rules out every weaker match below.
    if r_gen != j_gen:
        return "none", "Jr/Sr differs"

    # 6. One token, or an initial, on the review side.
    if len(r) == 1:
        if r[0] in (j[0], j[-1]):
            return "partial", "first or last name only"
        return "none", "single name does not match"
    if len(r) == 2 and (len(r[0]) == 1 or len(r[1]) == 1):
        if len(j) == 2:
            for i in (0, 1):
                first_ok = j[i].startswith(r[i]) or (i == 0 and j_raw.startswith(r[0]))
                if len(r[i]) == 1 and first_ok and r[1 - i] == j[1 - i]:
                    return "partial", "initial"
        return "none", "initial does not fit"

    # 7. One name's tokens are a proper subset of the other's.
    if len(r) >= 2 and len(j) >= 2 and (set(r) < set(j) or set(j) < set(r)):
        return "close", "extra name token"

    # 8. Typo in the first name or surname.
    # Limit: edit allowances are a guess tuned on 40 reviews; tune from reviewer corrections.
    if len(r) == len(j) >= 2 and r[0][0] == j[0][0] and r[1:-1] == j[1:-1]:
        first_allowed = 1 if min(len(r[0]), len(j[0])) >= 5 else 0
        last_allowed = 2 if min(len(r[-1]), len(j[-1])) >= 6 else 1
        if levenshtein(r[0], j[0]) <= first_allowed and levenshtein(r[-1], j[-1]) <= last_allowed:
            return "close", "typo"

    return "none", "different name"
