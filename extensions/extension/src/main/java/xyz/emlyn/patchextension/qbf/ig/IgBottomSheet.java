package xyz.emlyn.patchextension.qbf.ig;

import android.app.Activity;
import xyz.emlyn.patchextension.shared.ui.BottomSheet;
import xyz.emlyn.patchextension.shared.ui.MaterialSwitch;

public class IgBottomSheet extends BottomSheet {
    public IgBottomSheet(Activity activity) {
        super(activity);
    }

    @Override
    protected Style style(boolean night) {
        Style s = new Style();
        s.font = "IGUIBetav9_Regular";
        s.background = night ? IgColor.SHEET_BACKGROUND_NIGHT : IgColor.SHEET_BACKGROUND;
        s.handle = night ? IgColor.SHEET_HANDLE_NIGHT : IgColor.SHEET_HANDLE;
        s.text = night ? IgColor.TEXT_NIGHT : IgColor.TEXT;
        s.textSecondary = night ? IgColor.TEXT_SECONDARY_NIGHT : IgColor.TEXT_SECONDARY;
        s.divider = night ? IgColor.DIVIDER_NIGHT : IgColor.DIVIDER;
        s.scrim = night ? IgColor.SCRIM_NIGHT : IgColor.SCRIM;
        s.ripple = night ? IgColor.RIPPLE_NIGHT : IgColor.RIPPLE;
        s.corner = 32;
        s.handleW = 36;
        s.handleH = 4;
        return s;
    }

    // matches InstagramSettingsUI.entryBoolean
    @Override
    protected MaterialSwitch makeSwitch(Activity activity, boolean night) {
        return new MaterialSwitch(activity,
                "material_switch_selected_track", "material_switch_unselected_track",
                "material_switch_selected_handle", "material_switch_unselected_handle",
                null);
    }
}
