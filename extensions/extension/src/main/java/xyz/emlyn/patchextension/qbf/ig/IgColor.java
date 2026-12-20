package xyz.emlyn.patchextension.qbf.ig;

import xyz.emlyn.patchextension.qbf.ui.Color;

public class IgColor extends Color {
    public static final int BACKGROUND = 0xffffffff;
    public static final int BACKGROUND_NIGHT = 0xff0c1014;
    public static final int TEXT = 0xff0c1014;
    public static final int TEXT_NIGHT = 0xfff8f9f9;
    public static final int TEXT_SECONDARY = 0xff686f78;
    public static final int TEXT_SECONDARY_NIGHT = 0xffa2a9b4;
    public static final int ERR = 0xffe4010d;
    public static final int ERR_NIGHT = 0xfffe7180;
    public static final int SEARCH_FILL = 0xffeff2f5;
    public static final int SEARCH_FILL_NIGHT = 0xff25292e;

    public static final int SHEET_BACKGROUND = 0xffffffff;
    public static final int SHEET_BACKGROUND_NIGHT = 0xff191c1f;
    public static final int SHEET_HANDLE = TEXT_SECONDARY;
    public static final int SHEET_HANDLE_NIGHT = TEXT_SECONDARY_NIGHT;
    public static final int DIVIDER = 0xffe7eaee;
    public static final int DIVIDER_NIGHT = 0xff2b3036;
    public static final int SCRIM = 0x80000000; // ig's own sheet: 50% black in both modes
    public static final int SCRIM_NIGHT = SCRIM;
    public static final int RIPPLE = 0x1a0c1014; // text at 10%
    public static final int RIPPLE_NIGHT = 0x1af8f9f9;
}
