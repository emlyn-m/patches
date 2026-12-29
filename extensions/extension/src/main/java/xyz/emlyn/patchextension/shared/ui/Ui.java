package xyz.emlyn.patchextension.shared.ui;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.util.TypedValue;

// small view/resource helpers shared across patches
public final class Ui {
    private Ui() {
    }

    public static float density(Context ctx) {
        return ctx.getResources().getDisplayMetrics().density;
    }

    public static int dp(Context ctx, float v) {
        return Math.round(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    public static int sp(Context ctx, float v) {
        return Math.round(
                TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, ctx.getResources().getDisplayMetrics()));
    }

    public static Activity activity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity)
                return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }

    public static boolean isNight(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }
}
