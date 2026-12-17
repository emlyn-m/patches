package xyz.emlyn.patchextension.qbf.ig;

import android.app.Activity;
import xyz.emlyn.patchextension.shared.ui.BottomSheet;
import xyz.emlyn.patchextension.shared.ui.MaterialSwitch;

// todo: move these colors into the proper colorfile
public class IgBottomSheet extends BottomSheet {
    public IgBottomSheet(Activity activity) {
        super(activity);
    }

    @Override
    protected Style style(boolean night) {
        Style s = new Style();
        s.font = "IGUIBetav9_Regular";
        s.background = night ? 0xff191c1f : 0xffffffff;
        s.handle = night ? InstagramSettingsUI.IG_TEXT_SECONDARY_NIGHT : InstagramSettingsUI.IG_TEXT_SECONDARY;
        s.text = night ? InstagramSettingsUI.IG_TEXT_NIGHT : InstagramSettingsUI.IG_TEXT;
        s.textSecondary = night ? InstagramSettingsUI.IG_TEXT_SECONDARY_NIGHT
                : InstagramSettingsUI.IG_TEXT_SECONDARY;
        s.divider = night ? 0xff2b3036 : 0xffe7eaee;
        s.scrim = 0xb30c1014;
        s.ripple = night ? 0x1af8f9f9 : 0x1a0c1014; // text at 10%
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
