package xyz.emlyn.patchextension.qbf.ui;

import xyz.emlyn.patchextension.shared.ui.ColorMath;

public class Color {
    public static final int NONE = 0x00000000;
    public static final int OVERLAY_ALPHA = 0x50000000;

    public static final int AI_UNSCANNED = 0xffeeeeee;

    // scan failed -- limit to outlines only (overlap with AI readings)
    public static final int SCAN_ERROR = 0xffff7a00;

    // maximum reading (for color purposes) of only ai-assisted
    public static final double ASSISTED_WEIGHT = 0.7;

    // verdict scale stops (oklch: { p, L, C, hue° }), linear between stops
    // dark slate floor so a low reading just dims the image; hue runs 255 -> 398
    // (through rose, not green), so don't wrap these to [0, 360)
    private static final double[][] VERDICT_STOPS = {
            { 0.00, 0.34, 0.025, 255 }, // slate
            { 0.40, 0.45, 0.060, 330 }, // dusky rose
            { 0.70, 0.58, 0.150, 375 }, // rose-red
            { 1.00, 0.68, 0.190, 398 }, // ember
    };

    // lightness floor for marks drawn straight onto a dark ui (the slate end
    // vanishes on black)
    private static final double ON_DARK_MIN_L = 0.6;

    public static final int AI_AI = verdict_color(1);

    public static int verdict_color(double p, double certainty, boolean onDark) {
        p = ColorMath.clamp01(p);
        int i = 0;
        while (i < VERDICT_STOPS.length - 2 && p > VERDICT_STOPS[i + 1][0])
            i++;
        double[] a = VERDICT_STOPS[i], b = VERDICT_STOPS[i + 1];
        double t = (p - a[0]) / (b[0] - a[0]);

        double L = ColorMath.lerp(a[1], b[1], t);
        if (onDark)
            L = Math.max(L, ON_DARK_MIN_L);
        double C = ColorMath.lerp(a[2], b[2], t) * ColorMath.clamp01(certainty);
        double h = Math.toRadians(ColorMath.lerp(a[3], b[3], t));
        return ColorMath.oklch(L, C, h);
    }

    public static int verdict_color(double p, double certainty) {
        return verdict_color(p, certainty, false);
    }

    public static int verdict_color(double p) {
        return verdict_color(p, 1, false);
    }

    // api's coarse `Low`/`Medium`/`High`
    public static double certainty(String confidence) {
        if ("Low".equals(confidence))
            return 0.5;
        if ("Medium".equals(confidence))
            return 0.75;
        return 1;
    }
}
