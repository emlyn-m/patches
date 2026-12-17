package xyz.emlyn.patchextension.shared.text;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class Fuzzy {
    private static final Pattern WORD_SPLIT = Pattern.compile("[^\\p{L}\\p{N}]+");
    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    private Fuzzy() {
    }

    public static String normalize(String s) {
        if (s == null)
            return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD);
        return DIACRITICS.matcher(n).replaceAll("").toLowerCase(Locale.ROOT)
                .replace('’', '\'').replace('‘', '\'');
    }

    public static List<String> splitWords(String s) {
        List<String> out = new ArrayList<>();
        for (String w : WORD_SPLIT.split(s))
            if (!w.isEmpty())
                out.add(w);
        return out;
    }

    // distinct words
    public static String[] uniqueWords(String s) {
        Set<String> ws = new LinkedHashSet<>(splitWords(s));
        return ws.toArray(new String[0]);
    }

    public static List<String> tokenize(String s) {
        List<String> out = new ArrayList<>();
        if (s == null)
            return out;
        s = s.replace('“', '"').replace('”', '"');
        int i = 0, n = s.length();
        while (i < n) {
            while (i < n && Character.isWhitespace(s.charAt(i)))
                i++;
            if (i >= n)
                break;
            int start = i;
            int q = s.charAt(i) == '"' ? i : (s.charAt(i) == '-' && i + 1 < n && s.charAt(i + 1) == '"') ? i + 1 : -1;
            if (q >= 0) {
                int close = s.indexOf('"', q + 1);
                int end = close < 0 ? n : close;
                out.add(s.substring(start, end));
                i = close < 0 ? n : close + 1;
            } else {
                while (i < n && !Character.isWhitespace(s.charAt(i)))
                    i++;
                out.add(s.substring(start, i));
            }
        }
        return out;
    }

    public static int maxTyposSubstr(int len) {
        return len < 4 ? 0 : len < 8 ? 1 : 2;
    }

    public static int maxTyposPrefix(int len) {
        return len < 5 ? 0 : len < 10 ? 1 : 2;
    }

    public static boolean contains(String text, String[] words, String term) {
        if (text.contains(term))
            return true;
        int wk = maxTyposSubstr(term.length());
        int pk = maxTyposPrefix(term.length());
        if (wk == 0 && pk == 0)
            return false;
        for (String w : words) {
            if (wk > 0 && Math.abs(w.length() - term.length()) <= wk && distance(term, w, false) <= wk)
                return true;
            if (pk > 0 && w.length() >= term.length() - pk && distance(term, w, true) <= pk)
                return true;
        }
        return false;
    }

    public static int distance(String a, String b, boolean prefix) {
        int n = a.length(), m = b.length();
        int[] prev2 = new int[m + 1], prev = new int[m + 1], cur = new int[m + 1];
        for (int j = 0; j <= m; j++)
            prev[j] = j;
        for (int i = 1; i <= n; i++) {
            cur[0] = i;
            char ca = a.charAt(i - 1);
            for (int j = 1; j <= m; j++) {
                char cb = b.charAt(j - 1);
                int v = Math.min(Math.min(prev[j] + 1, cur[j - 1] + 1), prev[j - 1] + (ca == cb ? 0 : 1));
                if (i > 1 && j > 1 && ca == b.charAt(j - 2) && a.charAt(i - 2) == cb)
                    v = Math.min(v, prev2[j - 2] + 1);
                cur[j] = v;
            }
            int[] t = prev2;
            prev2 = prev;
            prev = cur;
            cur = t;
        }
        if (!prefix)
            return prev[m];
        int best = Integer.MAX_VALUE;
        for (int j = 0; j <= m; j++)
            best = Math.min(best, prev[j]);
        return best;
    }

    public static String closest(String v, String[] options) {
        for (String o : options)
            if (o.equals(v))
                return o;
        int budget = v.length() < 4 ? 0 : v.length() < 7 ? 1 : 2;
        if (budget == 0)
            return null;
        String best = null;
        int bestD = Integer.MAX_VALUE;
        boolean tie = false;
        for (String o : options) {
            int dist = distance(v, o, false);
            if (dist < bestD) {
                bestD = dist;
                best = o;
                tie = false;
            } else if (dist == bestD) {
                tie = true;
            }
        }
        return bestD <= budget && !tie ? best : null;
    }
}
