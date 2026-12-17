package xyz.emlyn.patchextension.shared.time;

import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import xyz.emlyn.patchextension.shared.text.Fuzzy;

/*
 * loose, human-typed date specs -> time periods. input is expected lowercase (Fuzzy.normalize).
 *
 * resolves: today, yesterday, mon..sun (most recent), dec / december (most recent),
 * dec15 / 15dec / dec-15, 2026, 2026-12, 2026-12-15, or a relative offset back from now:
 * 12h, 3d, 2w, 6mo, 1y (bare 'm' also means months; a relative offset is a zero-length
 * period at that instant).
 * android-free on purpose so it can be exercised off-device.
 */
public final class DateSpec {
    private static final Pattern REL = Pattern.compile("(\\d{1,4})(h|d|w|m|mo|y)");
    private static final Pattern ISO = Pattern.compile("(\\d{4})(?:-(\\d{1,2})(?:-(\\d{1,2}))?)?");
    private static final Pattern MONTH_DAY = Pattern.compile("([a-z]+)-?(\\d{1,2})|(\\d{1,2})-?([a-z]+)");

    private static final String[] MONTHS = { "january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december" };
    // Calendar.SUNDAY == 1
    private static final String[] WEEKDAYS = { "sunday", "monday", "tuesday", "wednesday", "thursday", "friday",
            "saturday" };

    private DateSpec() {
    }

    // [start, end) in epoch millis, or null if unparseable
    public static long[] parse(String v, long now, TimeZone tz) {
        Calendar c = Calendar.getInstance(tz, Locale.ROOT);
        c.setTimeInMillis(now);

        Matcher rm = REL.matcher(v);
        if (rm.matches()) {
            int n = Integer.parseInt(rm.group(1));
            String unit = rm.group(2);
            switch (unit) {
                case "h":
                    c.add(Calendar.HOUR_OF_DAY, -n);
                    break;
                case "d":
                    c.add(Calendar.DAY_OF_MONTH, -n);
                    break;
                case "w":
                    c.add(Calendar.DAY_OF_MONTH, -7 * n);
                    break;
                case "y":
                    c.add(Calendar.YEAR, -n);
                    break;
                default:
                    c.add(Calendar.MONTH, -n);
            }
            long t = c.getTimeInMillis();
            return new long[] { t, t };
        }

        startOfDay(c);
        if (v.equals("today") || v.equals("yesterday")) {
            if (v.equals("yesterday"))
                c.add(Calendar.DAY_OF_MONTH, -1);
            return day(c);
        }

        Matcher im = ISO.matcher(v);
        if (im.matches()) {
            int y = Integer.parseInt(im.group(1));
            c.set(Calendar.YEAR, y);
            c.set(Calendar.DAY_OF_MONTH, 1);
            if (im.group(2) == null) {
                c.set(Calendar.MONTH, Calendar.JANUARY);
                return span(c, Calendar.YEAR);
            }
            int m = Integer.parseInt(im.group(2));
            if (m < 1 || m > 12)
                return null;
            c.set(Calendar.MONTH, m - 1);
            if (im.group(3) == null)
                return span(c, Calendar.MONTH);
            int d = Integer.parseInt(im.group(3));
            if (d < 1 || d > c.getActualMaximum(Calendar.DAY_OF_MONTH))
                return null;
            c.set(Calendar.DAY_OF_MONTH, d);
            return day(c);
        }

        // only letters from here on are fuzzy-matched; require a few so "m" etc. don't
        // guess
        int wd = nameIndex(v, WEEKDAYS);
        if (wd >= 0) {
            int back = (c.get(Calendar.DAY_OF_WEEK) - (wd + 1) + 7) % 7;
            c.add(Calendar.DAY_OF_MONTH, -back);
            return day(c);
        }

        int month = nameIndex(v, MONTHS);
        if (month >= 0) {
            mostRecent(c, month, 1);
            return span(c, Calendar.MONTH);
        }

        Matcher md = MONTH_DAY.matcher(v);
        if (md.matches()) {
            String name = md.group(1) != null ? md.group(1) : md.group(4);
            int d = Integer.parseInt(md.group(2) != null ? md.group(2) : md.group(3));
            int mi = nameIndex(name, MONTHS);
            if (mi < 0 || d < 1)
                return null;
            if (!mostRecent(c, mi, d))
                return null;
            return day(c);
        }
        return null;
    }

    // moves c to day d of month m in the latest year that isn't in the future
    private static boolean mostRecent(Calendar c, int m, int d) {
        long today = c.getTimeInMillis();
        int year = c.get(Calendar.YEAR);
        for (int y = year; y >= year - 1; y--) {
            c.set(Calendar.DAY_OF_MONTH, 1);
            c.set(Calendar.YEAR, y);
            c.set(Calendar.MONTH, m);
            if (d > c.getActualMaximum(Calendar.DAY_OF_MONTH))
                return false;
            c.set(Calendar.DAY_OF_MONTH, d);
            if (c.getTimeInMillis() <= today)
                return true;
        }
        return true;
    }

    // accepts any unambiguous prefix of 3+ letters, or a whole name with a small
    // typo
    private static int nameIndex(String v, String[] names) {
        if (v.length() < 3 || !v.chars().allMatch(Character::isLetter))
            return -1;
        int hit = -1;
        for (int i = 0; i < names.length; i++) {
            if (names[i].startsWith(v)) {
                if (hit >= 0)
                    return -1;
                hit = i;
            }
        }
        if (hit >= 0)
            return hit;
        String c = Fuzzy.closest(v, names);
        if (c == null)
            return -1;
        for (int i = 0; i < names.length; i++)
            if (names[i].equals(c))
                return i;
        return -1;
    }

    private static void startOfDay(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    private static long[] day(Calendar c) {
        return span(c, Calendar.DAY_OF_MONTH);
    }

    private static long[] span(Calendar c, int field) {
        long start = c.getTimeInMillis();
        c.add(field, 1);
        return new long[] { start, c.getTimeInMillis() };
    }
}
