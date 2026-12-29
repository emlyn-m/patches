package xyz.emlyn.patchextension.qbf.twitter;

import java.util.Arrays;
import java.util.List;

import xyz.emlyn.patchextension.qbf.api.QbfJson;
import xyz.emlyn.patchextension.shared.ui.ColorMath;

final class Verdict {
    private Verdict() {
    }

    static String label(String predictionShort, float ai, float assisted, float human) {
        String prefix = "Human".equals(predictionShort) ? "H " : "AI";
        float score = "AI".equals(predictionShort) ? ai
                : "Mixed".equals(predictionShort) ? assisted : human;
        return prefix + " " + Math.round(100 * score) + "%";
    }

    static String labelLong(String predictionShort, float ai, float assisted, float human) {
        if ("Human".equals(predictionShort))
            return Math.round(100 * human) + "% Human";
        if ("AI".equals(predictionShort))
            return Math.round(100 * ai) + "% AI";
        if ("Mixed".equals(predictionShort))
            return Math.round(100 * assisted) + "% AI-assisted";
        String ai_pct = Math.round(100 * ai) + "% AI";
        return predictionShort == null || predictionShort.isEmpty() ? ai_pct : predictionShort + ": " + ai_pct;
    }

    static int color(float ai, float assisted) {
        return TwtColor.verdict_color(ai + TwtColor.ASSISTED_WEIGHT * assisted);
    }

    private static final List<String> CONFIDENCE = Arrays.asList("Low", "Medium", "High");

    // weighted by char span, matching fraction_* derivation
    // percentage iff `calibrated_confidence` (undocumented) present
    static String confidence(List<QbfJson.TextScan.Window> windows) {
        float rank = 0, score = 0, total = 0;
        for (QbfJson.TextScan.Window w : windows) {
            int len = w.end_index - w.start_index;
            rank += len * CONFIDENCE.indexOf(w.confidence);
            score += len * w.calibrated_confidence;
            total += len;
        }
        String label = CONFIDENCE.get(Math.round(rank / total));
        return Float.isNaN(score) ? label : label + " (" + Math.round(100 * score / total) + "%)";
    }

    static int textColor(int bg, boolean night) {
        return night ? ColorMath.textOn(bg) : TwtColor.TEXT_NIGHT;
    }
}
