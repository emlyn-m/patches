package xyz.emlyn.patchextension.qbf.ig;

import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import xyz.emlyn.patchextension.shared.text.Fuzzy;
import xyz.emlyn.patchextension.shared.time.DateSpec;

final class HistoryQuery {
    enum Kind {
        AI, MIXED, UNSURE, HUMAN
    }

    static final class Doc {
        final String text;
        final String[] words;
        final Kind verdict;
        final boolean c2pa;
        final float ai;
        final long at;

        Doc(String text, String prediction, float ai, boolean c2pa, long at) {
            this.text = Fuzzy.normalize(text == null ? "" : text);
            this.words = Fuzzy.uniqueWords(this.text);
            this.verdict = verdictOf(prediction, ai, c2pa);
            this.c2pa = c2pa;
            this.ai = ai;
            this.at = at;
        }

        static Doc of(ScanHistory.Entry e) {
            return new Doc(e.caption, e.prediction, e.aiLikelihood, e.isC2pa(), e.scannedAt);
        }
    }

    private interface Term {
        boolean test(Doc d);
    }

    private static final Pattern SCORE = Pattern.compile("(ai|human):?(>=|<=|>|<|=)(\\d{1,3})%?");
    private static final String[] KEYS = { "is", "on", "since", "until", "before", "after" };
    private static final String[] VERDICTS = { "ai", "c2pa", "mixed", "mix", "partial", "unsure", "human", "h" };

    private final List<Term> terms = new ArrayList<>();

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

            Term t = phrase ? phraseTerm(tok) : filterTerm(tok, now, tz);
            if (t == FILTER_INCOMPLETE)
                continue;
            if (t == null)
                t = textTerms(tok);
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

    // half-typed filter (`is:`, `on:yest`) -- ignore rather than match nothing
    private static final Term FILTER_INCOMPLETE = d -> true;

    private static Term filterTerm(String tok, long now, TimeZone tz) {
        Matcher sm = SCORE.matcher(tok);
        if (sm.matches()) {
            boolean human = sm.group(1).equals("human");
            String op = sm.group(2);
            float pct = Integer.parseInt(sm.group(3)) / 100f;
            return d -> compare(human ? 1 - d.ai : d.ai, op, pct);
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
            String v = Fuzzy.closest(value, VERDICTS);
            if (v == null)
                return FILTER_INCOMPLETE;
            switch (v) {
                case "c2pa":
                    return d -> d.c2pa;
                case "ai":
                    return d -> d.verdict == Kind.AI;
                case "unsure":
                    return d -> d.verdict == Kind.UNSURE;
                case "human":
                case "h":
                    return d -> d.verdict == Kind.HUMAN;
                default:
                    return d -> d.verdict == Kind.MIXED;
            }
        }

        long[] p = DateSpec.parse(value, now, tz);
        if (p == null)
            return FILTER_INCOMPLETE;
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

    // see QbfJson.ImageScan.prediction
    static Kind verdictOf(String prediction, float ai, boolean c2pa) {
        if (c2pa)
            return Kind.AI;
        if (prediction != null) {
            switch (prediction) {
                case "AI Detected":
                case "Likely AI":
                    return Kind.AI;
                case "Partially AI":
                    return Kind.MIXED;
                case "Unsure":
                    return Kind.UNSURE;
                case "Likely No AI":
                case "No AI":
                    return Kind.HUMAN;
                default:
                    break;
            }
        }
        if (ai >= 0.7f)
            return Kind.AI;
        return ai <= 0.3f ? Kind.HUMAN : Kind.UNSURE;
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
