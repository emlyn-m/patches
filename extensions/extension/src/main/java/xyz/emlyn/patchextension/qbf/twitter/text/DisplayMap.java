package xyz.emlyn.patchextension.qbf.twitter.text;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class DisplayMap {
    private static final class Seg {
        final int rawStart, rawEnd; // fullText coords
        int dispStart = -1, dispEnd = -1;
        // offset (from rawStart) of display char `i`
        final int[] rawIndex;

        Seg(int rawStart, int rawEnd, int[] rawIndex) {
            this.rawStart = rawStart;
            this.rawEnd = rawEnd;
            this.rawIndex = rawIndex;
        }

        boolean linear() {
            return rawIndex != null;
        }

        boolean placed() {
            return dispStart >= 0;
        }
    }

    private final int base;
    private final int cutLength;
    private final List<Seg> segs;

    private DisplayMap(int base, int cutLength, List<Seg> segs) {
        this.base = base;
        this.cutLength = cutLength;
        this.segs = segs;
    }

    public int base() {
        return base;
    }

    public static DisplayMap build(String fullText, String cutText, int baseHint, int[] entStarts, int[] entEnds,
            String[] entDisplay, String built) {
        if (fullText == null || cutText == null || built == null || cutText.isEmpty())
            return null;
        int base = baseHint >= 0 && fullText.startsWith(cutText, baseHint) ? baseHint : fullText.indexOf(cutText);
        return buildAt(base, cutText, entStarts, entEnds, entDisplay, built);
    }

    // entity-less text
    public static DisplayMap buildPlain(String fullText, int rawFrom, String built) {
        if (fullText == null || built == null || built.isEmpty())
            return null;
        HtmlUnescape.Result u = HtmlUnescape.unescape(fullText);
        int from = 0;
        while (from < u.text.length() && u.rawIndex[from] < rawFrom)
            from++;
        String prefix = built.substring(0, Math.min(built.length(), 32));
        int idx = u.text.indexOf(prefix, from);
        if (idx < 0)
            idx = u.text.indexOf(prefix);
        if (idx < 0)
            return null;
        int n = 0;
        while (n < built.length() && idx + n < u.text.length() && u.text.charAt(idx + n) == built.charAt(n))
            n++;
        int rawStart = u.rawIndex[idx];
        int rawEnd = u.rawIndex[idx + n];
        return buildAt(rawStart, fullText.substring(rawStart, rawEnd), new int[0], new int[0], new String[0], built);
    }

    private static DisplayMap buildAt(int base, String cutText, int[] entStarts, int[] entEnds, String[] entDisplay,
            String built) {
        if (base < 0 || cutText.isEmpty())
            return null;

        int len = cutText.length();
        int cpLen = cutText.codePointCount(0, len);
        int[][] ents = new int[entStarts.length][];
        int nEnts = 0;
        for (int i = 0; i < entStarts.length; i++) {
            if (entStarts[i] >= 0 && entStarts[i] < entEnds[i] && entEnds[i] <= cpLen) {
                ents[nEnts++] = new int[] {
                        cutText.offsetByCodePoints(0, entStarts[i]),
                        cutText.offsetByCodePoints(0, entEnds[i]),
                        i };
            }
        }
        ents = Arrays.copyOf(ents, nEnts);
        Arrays.sort(ents, (a, b) -> Integer.compare(a[0], b[0]));

        List<Seg> segs = new ArrayList<>();
        int pos = 0;
        int cursor = 0;
        for (int[] e : ents) {
            if (e[0] < pos)
                continue; // overlapping, skip
            cursor = addGap(segs, cutText, base, pos, e[0], built, cursor, e[1] >= len ? TRIM_FALLBACK : TRIM_NONE);
            if (cursor < 0)
                return null;

            Seg s = new Seg(base + e[0], base + e[1], null);
            String disp = e[2] < entDisplay.length ? entDisplay[e[2]] : null;
            if (disp == null)
                disp = HtmlUnescape.unescape(cutText.substring(e[0], e[1])).text;
            int at = placeEntity(built, disp, cursor);
            if (at >= 0) {
                s.dispStart = cursor;
                s.dispEnd = at + disp.length();
                cursor = s.dispEnd;
            }
            segs.add(s);
            pos = e[1];
        }
        if (addGap(segs, cutText, base, pos, len, built, cursor, TRIM_ALWAYS) < 0)
            return null;

        for (int i = 0; i < segs.size(); i++) {
            Seg s = segs.get(i);
            if (s.placed())
                continue;
            int start = 0;
            for (int j = i - 1; j >= 0; j--) {
                if (segs.get(j).placed()) {
                    start = segs.get(j).dispEnd;
                    break;
                }
            }
            int end = built.length();
            for (int j = i + 1; j < segs.size(); j++) {
                if (segs.get(j).placed()) {
                    end = segs.get(j).dispStart;
                    break;
                }
            }
            if (end < start)
                return null;
            s.dispStart = start;
            s.dispEnd = end;
        }

        return new DisplayMap(base, len, segs);
    }

    private static int placeEntity(String built, String disp, int cursor) {
        if (disp.isEmpty())
            return -1;
        if (built.startsWith(disp, cursor))
            return cursor;
        if (built.startsWith(disp, cursor + 1))
            return cursor + 1;
        return -1;
    }

    private static final int TRIM_NONE = 0, TRIM_FALLBACK = 1, TRIM_ALWAYS = 2;

    private static int addGap(List<Seg> segs, String cutText, int base, int from, int to, String built, int cursor,
            int trim) {
        if (from >= to)
            return cursor;
        HtmlUnescape.Result u = HtmlUnescape.unescape(cutText.substring(from, to));
        String text = u.text;
        int[] rawIndex = u.rawIndex;
        int anchor = trim == TRIM_ALWAYS ? -1 : built.indexOf(text, cursor);
        if (anchor < 0 && trim != TRIM_NONE) {
            int n = rtrimmedLength(text);
            if (n == 0)
                return cursor; // all whitespace, renders nothing
            if (n < text.length()) {
                text = text.substring(0, n);
                rawIndex = Arrays.copyOf(rawIndex, n + 1);
            }
            anchor = built.indexOf(text, cursor);
        }
        if (anchor < 0)
            return -1;

        Seg s = new Seg(base + from, base + from + rawIndex[text.length()], rawIndex);
        s.dispStart = anchor;
        s.dispEnd = anchor + text.length();
        segs.add(s);
        return s.dispEnd;
    }

    // matches twitters.
    private static int rtrimmedLength(String s) {
        int n = s.length();
        while (n > 0) {
            char c = s.charAt(n - 1);
            if (!Character.isSpaceChar(c) && c != '\n' && c != '\r')
                break;
            n--;
        }
        return n;
    }

    public int[] mapRange(int rawStart, int rawEnd) {
        int rs = Math.max(rawStart, base);
        int re = Math.min(rawEnd, base + cutLength);
        if (rs >= re)
            return null;
        int ds = mapStart(rs);
        int de = mapEnd(re);
        if (ds < 0 || de < 0 || ds >= de)
            return null;
        return new int[] { ds, de };
    }

    public boolean failed(int rawStart, int rawEnd) {
        int rs = Math.max(rawStart, base);
        int re = Math.min(rawEnd, base + cutLength);
        return rs < re && (mapStart(rs) < 0 || mapEnd(re) < 0);
    }

    private int mapStart(int r) {
        for (Seg s : segs) {
            if (r >= s.rawEnd)
                continue;
            if (r < s.rawStart || !s.linear())
                return s.dispStart;
            return s.dispStart + firstAtOrAfter(s.rawIndex, r - s.rawStart);
        }
        return -1;
    }

    private int mapEnd(int r) {
        for (int i = segs.size() - 1; i >= 0; i--) {
            Seg s = segs.get(i);
            if (r <= s.rawStart)
                continue;
            if (r > s.rawEnd || !s.linear())
                return s.dispEnd;
            return s.dispStart + firstAtOrAfter(s.rawIndex, r - s.rawStart);
        }
        return -1;
    }

    private static int firstAtOrAfter(int[] rawIndex, int local) {
        for (int k = 0; k < rawIndex.length; k++) {
            if (rawIndex[k] >= local)
                return k;
        }
        return rawIndex.length - 1;
    }
}
