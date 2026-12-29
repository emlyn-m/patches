package xyz.emlyn.patchextension.qbf.twitter;

import android.app.Activity;
import xyz.emlyn.patchextension.shared.ui.BottomSheet;
import xyz.emlyn.patchextension.shared.ui.MaterialSwitch;

public class TwtBottomSheet extends BottomSheet {
    public TwtBottomSheet(Activity activity) {
        super(activity);
    }

    @Override
    protected Style style(boolean night) {
        Style s = new Style();
        s.font = "chirp_regular_400";
        s.background = night ? TwtColor.BACKGROUND_NIGHT : TwtColor.BACKGROUND;
        s.handle = night ? TwtColor.SHEET_HANDLE_NIGHT : TwtColor.SHEET_HANDLE;
        s.text = night ? TwtColor.TEXT_NIGHT : TwtColor.TEXT;
        s.textSecondary = night ? TwtColor.TEXT_SECONDARY_NIGHT : TwtColor.TEXT_SECONDARY;
        s.divider = night ? TwtColor.DIVIDER_NIGHT : TwtColor.DIVIDER;
        s.scrim = night ? TwtColor.SCRIM_NIGHT : TwtColor.SCRIM;
        s.ripple = night ? TwtColor.RIPPLE_NIGHT : TwtColor.RIPPLE;
        s.corner = 28;
        s.handleW = 32;
        s.handleH = 4;
        return s;
    }

    // matches TwitterSettingsUI.entryBoolean
    @Override
    protected MaterialSwitch makeSwitch(Activity activity, boolean night) {
        MaterialSwitch sw = new MaterialSwitch(activity,
                "mtrl_switch_track", "mtrl_switch_track_decoration",
                "mtrl_switch_thumb_checked", "mtrl_switch_thumb_unchecked",
                night ? "ThemeOverlay.Material3.Dark" : "ThemeOverlay.Material3.Light");
        int secondary = night ? TwtColor.TEXT_SECONDARY_NIGHT : TwtColor.TEXT_SECONDARY;
        sw.setTints(night ? TwtColor.ACCENT_NIGHT : TwtColor.ACCENT, secondary,
                night ? TwtColor.BACKGROUND_NIGHT : TwtColor.BACKGROUND, secondary);
        return sw;
    }
}
