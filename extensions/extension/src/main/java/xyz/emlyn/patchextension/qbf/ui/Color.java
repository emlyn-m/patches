package xyz.emlyn.patchextension.qbf.ui;

class Tuple {
    public double x;
    public double y;
    public double z;

    Tuple(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    int toRgbInt() {
        return ((((int) Math.round(255 * this.x)) & 0xff) << 16)
                | ((((int) Math.round(255 * this.y)) & 0xff) << 8)
                | (((int) Math.round(255 * this.z)) & 0xff);

    }
}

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

    // lightness floor for marks drawn straight onto a dark ui (the slate end vanishes on black)
    private static final double ON_DARK_MIN_L = 0.6;

    public static final int AI_AI = verdict_color(1);

    public static int verdict_color(double p, double certainty, boolean onDark) {
        p = clamp01(p);
        int i = 0;
        while (i < VERDICT_STOPS.length - 2 && p > VERDICT_STOPS[i + 1][0])
            i++;
        double[] a = VERDICT_STOPS[i], b = VERDICT_STOPS[i + 1];
        double t = (p - a[0]) / (b[0] - a[0]);

        double L = lerp(a[1], b[1], t);
        if (onDark)
            L = Math.max(L, ON_DARK_MIN_L);
        double C = lerp(a[2], b[2], t) * clamp01(certainty);
        double h = Math.toRadians(lerp(a[3], b[3], t));
        return 0xff000000 | oklchToRgb(L, C, h).toRgbInt();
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

    // black text reads better than white on it (wcag contrast)
    public static boolean isLight(int color) {
        double y = 0.2126 * linearize(((color >> 16) & 0xff) / 255.)
                + 0.7152 * linearize(((color >> 8) & 0xff) / 255.)
                + 0.0722 * linearize((color & 0xff) / 255.);
        // black wins when (y+.05)/(.05) > (1.05)/(y+.05)
        return y >= 0.179;
    }

    public static int textOn(int bg) {
        return isLight(bg) ? 0xff000000 : 0xffffffff;
    }

    // utility methods
    private static double clamp01(double x) {
        return Math.max(0, Math.min(1, x));
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double linearize(double x) {
        return (x >= 0.04045) ? Math.pow((x + 0.055) / 1.055, 2.4) : x / 12.92;
    }

    private static double inv_linearize(double x) {
        return (x >= 0.0031308) ? (1.055 * Math.pow(x, 1.0 / 2.4)) - 0.055 : 12.92 * x;
    }

    // linear srgb
    private static Tuple oklabToLinear(double L, double a, double b) {
        double l = Math.pow(L + 0.3963377774 * a + 0.2158037573 * b, 3);
        double m = Math.pow(L - 0.1055613458 * a - 0.0638541728 * b, 3);
        double s = Math.pow(L - 0.0894841775 * a - 1.2914855480 * b, 3);

        return new Tuple(
                +4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
                -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
                -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s);
    }

    private static boolean inGamut(Tuple c) {
        double e = 1e-4;
        return c.x >= -e && c.x <= 1 + e && c.y >= -e && c.y <= 1 + e && c.z >= -e && c.z <= 1 + e;
    }

    // out of gamut -> drop chroma until it fits, keeping L and hue (rather than
    // clipping channels)
    private static Tuple oklchToRgb(double L, double C, double h) {
        Tuple out = oklabToLinear(L, C * Math.cos(h), C * Math.sin(h));
        if (!inGamut(out)) {
            double lo = 0, hi = C;
            for (int i = 0; i < 16; i++) {
                double mid = (lo + hi) / 2;
                if (inGamut(oklabToLinear(L, mid * Math.cos(h), mid * Math.sin(h))))
                    lo = mid;
                else
                    hi = mid;
            }
            out = oklabToLinear(L, lo * Math.cos(h), lo * Math.sin(h));
        }
        out.x = inv_linearize(clamp01(out.x));
        out.y = inv_linearize(clamp01(out.y));
        out.z = inv_linearize(clamp01(out.z));
        return out;
    }
}
