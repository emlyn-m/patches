package xyz.emlyn.patchextension.qbf.twitter;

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

    static int textColor(int bg, boolean night) {
        return night ? ColorMath.textOn(bg) : TwtColor.TEXT_NIGHT;
    }
}
