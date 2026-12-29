package xyz.emlyn.patchextension.qbf.twitter.text;

import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;
import xyz.emlyn.patchextension.qbf.api.QbfJson;
import xyz.emlyn.patchextension.qbf.twitter.Compose;
import xyz.emlyn.patchextension.qbf.twitter.Tweet;
import xyz.emlyn.patchextension.qbf.twitter.TwitterRepository;
import xyz.emlyn.patchextension.qbf.twitter.TwtColor;
import xyz.emlyn.patchextension.qbf.ui.Color;

import java.util.List;

@SuppressWarnings("unused")
public class QbfText {
    private static String currentFullText;
    private static String currentRichText;
    private static Object scanVersion;
    private static int rangeStart;

    public static void onBuildEntry(String fullText) {
        currentFullText = fullText;
    }

    public static void onStyle(Object builder, String cutText, Object entities) {
        try {
            String full = currentFullText;
            if (full == null)
                return;

            List<?> ents = (List<?>) entities;
            int[] starts = new int[ents.size()];
            int[] ends = new int[ents.size()];
            String[] display = new String[ents.size()];
            for (int i = 0; i < ents.size(); i++) {
                starts[i] = TextStubs.entityStart(ents.get(i));
                ends[i] = TextStubs.entityEnd(ents.get(i));
                display[i] = TextStubs.entityDisplayUrl(ents.get(i));
            }

            String built = Compose.builderText(builder);
            int baseHint = rawRangeStart(full);
            DisplayMap map = DisplayMap.build(full, cutText, baseHint, starts, ends, display, built);
            if (map == null) {
                StringBuilder sb = new StringBuilder("couldn't map text:");
                sb.append("\n  cut=").append(quote(cutText));
                sb.append("\n  built=").append(quote(built));
                sb.append("\n  baseHint=").append(baseHint).append(" indexOf=").append(full.indexOf(cutText));
                for (int i = 0; i < ents.size(); i++)
                    sb.append("\n  ent[").append(starts[i]).append(',').append(ends[i]).append(") disp=")
                            .append(quote(display[i]));
                Logging.log(Lvl.Warning, sb.toString());
                return;
            }
            TwitterRepository.putMap(full, map);
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "onStyle threw: " + t);
        }
    }

    public static Object decorate(Object annotated) {
        try {
            // attach state change listener
            Compose.stateGet(scanVersion());

            String full = currentFullText;
            if (full == null)
                return annotated;
            TextRecord rec = TwitterRepository.recordFor(full);
            if (rec == null || rec.id == null || rec.map == null)
                return annotated;
            Tweet entry = TwitterRepository.entry(rec.id);
            if (entry == null || !entry.overlayVisible || entry.scanMap == null)
                return annotated;
            QbfJson.TextScan result = entry.result;
            if (result == null || result.windows == null || result.windows.isEmpty())
                return annotated;

            return applyWindows(annotated, rec.map, entry, result);
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "decorate threw: " + t);
            return annotated;
        }
    }

    // full text (entityless)
    public static void onRichTextEntry(String fullText) {
        currentRichText = fullText;
    }

    public static void onDisplayRange(Object range) {
        try {
            rangeStart = range == null ? 0 : Math.max(0, TextStubs.rangeStart(range));
        } catch (Throwable t) {
            rangeStart = 0;
            Logging.log(Lvl.Error, "onDisplayRange threw: " + t);
        }
    }

    private static int rawRangeStart(String full) {
        if (full == null || !full.equals(currentRichText))
            return -1;
        if (rangeStart == 0)
            return 0;
        int cps = full.codePointCount(0, full.length());
        return full.offsetByCodePoints(0, Math.min(rangeStart, cps));
    }

    // entityless posts
    public static Object decoratePlain(Object annotated) {
        try {
            Compose.stateGet(scanVersion());

            String full = currentRichText;
            if (full == null)
                return annotated;
            TextRecord rec = TwitterRepository.recordFor(full);
            if (rec == null || rec.id == null)
                return annotated;
            Tweet entry = TwitterRepository.entry(rec.id);
            if (entry == null || !entry.overlayVisible || entry.scanMap == null)
                return annotated;
            QbfJson.TextScan result = entry.result;
            if (result == null || result.windows == null || result.windows.isEmpty())
                return annotated;

            DisplayMap map = rec.map;
            if (map == null) {
                map = DisplayMap.buildPlain(full, rawRangeStart(full), annotated.toString());
                if (map == null) {
                    Logging.log(Lvl.Warning, "couldn't map plain text: " + full);
                    return annotated;
                }
                TwitterRepository.putMap(full, map);
            }
            return applyWindows(annotated, map, entry, result);
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "decoratePlain threw: " + t);
            return annotated;
        }
    }

    private static Object applyWindows(Object annotated, DisplayMap map, Tweet entry, QbfJson.TextScan result) {
        int[] scanToRaw = entry.scanMap.rawIndex;
        int maxScan = scanToRaw.length - 1;
        int length = ((CharSequence) annotated).length();

        Object builder = null;
        for (QbfJson.TextScan.Window w : result.windows) {
            int color = colorFor(w.label);
            if (color == TwtColor.NONE)
                continue;
            int s = Math.max(0, Math.min(w.start_index, maxScan));
            int e = Math.max(0, Math.min(w.end_index, maxScan));
            int[] d = map.mapRange(scanToRaw[s], scanToRaw[e]);
            if (d == null || d[1] > length) {
                if (d != null || map.failed(scanToRaw[s], scanToRaw[e]))
                    Logging.log(Lvl.Warning, "couldn't place highlight window for <" + entry.id + ">");
                continue;
            }

            if (builder == null)
                builder = Compose.builderFrom(annotated);
            Compose.builderAddStyle(builder, Compose.spanStyleBackground(Compose.packColor(color)), d[0], d[1]);
        }
        return builder == null ? annotated : Compose.builderBuild(builder);
    }

    public static void bumpScanVersion() {
        try {
            Object state = scanVersion();
            Compose.stateSet(state, ((Integer) Compose.stateGet(state)) + 1);
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "bumpScanVersion threw: " + t);
        }
    }

    private static Object scanVersion() {
        if (scanVersion == null)
            scanVersion = Compose.mutableStateOf(0);
        return scanVersion;
    }

    private static String quote(String s) {
        if (s == null)
            return "null";
        return "\"" + s.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r") + "\"";
    }

    // translucent highlight for a scan window, NONE for human
    public static int colorFor(String label) {
        double p;
        if ("AI-Generated".equals(label))
            p = 1;
        else if ("AI-Assisted".equals(label))
            p = TwtColor.ASSISTED_WEIGHT;
        else
            return TwtColor.NONE;
        return (TwtColor.verdict_color(p) & 0x00ffffff) | TwtColor.OVERLAY_ALPHA;
    }
}
