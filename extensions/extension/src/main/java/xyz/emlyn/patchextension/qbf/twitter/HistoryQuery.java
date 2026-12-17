package xyz.emlyn.patchextension.qbf.twitter;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import xyz.emlyn.patchextension.shared.text.Fuzzy;
import xyz.emlyn.patchextension.shared.time.DateSpec;

final class HistoryQuery {
    enum Kind {
        AI, MIXED, HUMAN
    }

    static final class Doc {
        final String text;
        final String[] words;
        final Kind verdict;
        final float ai, mixed, human;
        final long at;

        Doc(String text, String predictionShort, float ai, float mixed, float human, long at) {
            this.text = Fuzzy.normalize(text);
            this.words = Fuzzy.uniqueWords(this.text);
            this.verdict = verdictOf(predictionShort, ai, mixed, human);
            this.ai = ai;
            this.mixed = mixed;
            this.human = human;
            this.at = at;
        }

        static Doc of(ScanHistory.Entry e) {
            return new Doc(e.text, e.predictionShort, e.fractionAi, e.fractionAiAssisted, e.fractionHuman,
                    e.scannedAt);
        }
    }

    private interface Term {
        boolean test(Doc d);
    }

    private static final Pattern SCORE = Pattern.compile("(ai|mixed|human):?(>=|<=|>|<|=)(\\d{1,3})%?");
    private static final String[] KEYS = { "is", "on", "since", "until", "before", "after" };

    private final List<Term> terms = new ArrayList<>();
    private final Set<String> activeFilters = new LinkedHashSet<>();

    private HistoryQuery() {
    }

    static HistoryQuery parse(String query) {
        return parse(query, System.currentTimeMillis(), TimeZone.getDefault());
    }

    static HistoryQuery parse(String query, long now, TimeZone tz) {
        HistoryQuery q = new HistoryQuery();
        for (String raw : Fuzzy.tokenize(query)) {
            boolean phrase = raw.startsWith("\"");
            String tok = phrase ? raw.substring(1) : raw;
            boolean neg = false;
            if (!phrase && tok.startsWith("-") && tok.length() > 1) {
                neg = true;
                tok = tok.substring(1);
                if (tok.startsWith("\"")) {
                    phrase = true;
                    tok = tok.substring(1);
                }
            }
            tok = Fuzzy.normalize(tok);
            if (tok.isEmpty())
                continue;

            Term t = phrase ? phraseTerm(tok) : q.filterTerm(tok, now, tz);
            if (t == FILTER_INCOMPLETE)
                continue;
            if (t == null)
                t = textTerms(tok);
            if (t == null)
                continue;
            if (neg) {
                Term inner = t;
                t = d -> !inner.test(d);
            }
            q.terms.add(t);
        }
        return q;
    }

    boolean matches(Doc d) {
        for (Term t : terms)
            if (!t.test(d))
                return false;
        return true;
    }

    boolean isEmpty() {
        return terms.isEmpty();
    }

    private static final Term FILTER_INCOMPLETE = d -> true;

    private Term filterTerm(String tok, long now, TimeZone tz) {
        Matcher sm = SCORE.matcher(tok);
        if (sm.matches()) {
            String which = sm.group(1);
            String op = sm.group(2);
            float pct = Integer.parseInt(sm.group(3)) / 100f;
            return d -> compare(score(d, which), op, pct);
        }

        int colon = tok.indexOf(':');
        if (colon <= 0)
            return null;
        String key = Fuzzy.closest(tok.substring(0, colon), KEYS);
        if (key == null)
            return null;
        String value = tok.substring(colon + 1);
        if (value.isEmpty())
            return FILTER_INCOMPLETE;

        if (key.equals("is")) {
            Kind v = parseVerdict(value);
            if (v == null)
                return FILTER_INCOMPLETE;
            activeFilters.add("is:" + v.name().toLowerCase(Locale.ROOT));
            return d -> d.verdict == v;
        }

        long[] p = DateSpec.parse(value, now, tz);
        if (p == null)
            return FILTER_INCOMPLETE;
        activeFilters.add(key + ":" + value);
        long start = p[0], end = p[1];
        switch (key) {
            case "on":
                return d -> d.at >= start && d.at < end;
            case "since":
                return d -> d.at >= start;
            case "until":
                return d -> d.at < end;
            case "after":
                return d -> d.at >= end;
            case "before":
                return d -> d.at < start;
            default:
                return null;
        }
    }

    private static float score(Doc d, String which) {
        switch (which) {
            case "ai":
                return d.ai;
            case "mixed":
                return d.mixed;
            default:
                return d.human;
        }
    }

    private static boolean compare(float v, String op, float x) {
        float r = Math.round(v * 100) / 100f;
        switch (op) {
            case ">":
                return r > x;
            case "<":
                return r < x;
            case ">=":
                return r >= x;
            case "<=":
                return r <= x;
            default:
                return Math.abs(r - x) < 0.005f;
        }
    }

    static Kind verdictOf(String predictionShort, float ai, float mixed, float human) {
        if ("AI".equals(predictionShort))
            return Kind.AI;
        if ("Mixed".equals(predictionShort))
            return Kind.MIXED;
        if ("Human".equals(predictionShort))
            return Kind.HUMAN;
        if (ai >= mixed && ai >= human)
            return Kind.AI;
        return mixed >= human ? Kind.MIXED : Kind.HUMAN;
    }

    private static Kind parseVerdict(String v) {
        String c = Fuzzy.closest(v, new String[] { "ai", "mixed", "mix", "assisted", "human", "h" });
        if (c == null)
            return null;
        switch (c) {
            case "ai":
                return Kind.AI;
            case "human":
            case "h":
                return Kind.HUMAN;
            default:
                return Kind.MIXED;
        }
    }

    private static Term phraseTerm(String phrase) {
        return d -> d.text.contains(phrase);
    }

    private static Term textTerms(String tok) {
        List<String> parts = Fuzzy.splitWords(tok);
        if (parts.isEmpty()) {
            // plain substring for pure punctuation / emoji
            return d -> d.text.contains(tok);
        }
        return d -> {
            if (d.text.contains(tok))
                return true;
            for (String p : parts)
                if (!Fuzzy.contains(d.text, d.words, p))
                    return false;
            return true;
        };
    }
}
