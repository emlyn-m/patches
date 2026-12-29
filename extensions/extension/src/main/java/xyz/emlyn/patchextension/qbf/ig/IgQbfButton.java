package xyz.emlyn.patchextension.qbf.ig;

import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;
import xyz.emlyn.patchextension.qbf.api.QbfJson;
import xyz.emlyn.patchextension.qbf.ui.Color;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;
import xyz.emlyn.patchextension.shared.Threads;
import xyz.emlyn.patchextension.shared.ui.BottomSheet;
import xyz.emlyn.patchextension.shared.ui.Ui;

@SuppressWarnings("unused")
public class IgQbfButton {
    private static final Map<String, Integer> drawableRes = new HashMap<>();

    private static Context context() throws Exception {
        return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
    }

    public static void showToast(String msg) {
        showToast(msg, Toast.LENGTH_SHORT);
    }

    private static final long TOAST_DEDUP_MS = 5000;
    private static String lastToast = null;
    private static long lastToastAt = 0;

    public static void showToast(String msg, int duration) {
        if (!Threads.isMain()) {
            Threads.main(() -> showToast(msg, duration));
            return;
        }
        // main thread only from here. skip repeats so failures don't queue a pile of
        // identical toasts
        long now = SystemClock.uptimeMillis();
        if (msg == null || (msg.equals(lastToast) && now - lastToastAt < TOAST_DEDUP_MS))
            return;
        lastToast = msg;
        lastToastAt = now;
        Context context;
        try {
            context = context();
            Toast.makeText(context, msg, duration).show();
        } catch (Exception e) {
            Logging.log(Lvl.Error, "Unable to fetch context! Not showing toast: " + msg);
            return;
        }
    }

    public static int iconRes() {
        return drawableRes("ic_lens_instagram");
    }

    private static synchronized int drawableRes(String name) {
        Integer cached = drawableRes.get(name);
        if (cached != null)
            return cached;
        int res = 0;
        try {
            Context context = context();
            res = context.getResources().getIdentifier(name, "drawable", context.getPackageName());
            if (res == 0)
                Logging.log(Lvl.Error, name + " drawable not found");
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "qbf.ig drawableRes threw: " + t);
        }
        drawableRes.put(name, res);
        return res;
    }

    private static Drawable loadDrawable(int res) {
        try {
            return res == 0 ? null : context().getDrawable(res);
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "qbf.ig drawable load threw: " + t);
            return null;
        }
    }

    static String c2paMessage(QbfJson.ImageScan result) {
        return "Partially AI".equals(result.prediction)
                ? "Content Credentials show this image was edited with an AI tool."
                : "Content Credentials show this image was generated with an AI tool.";
    }

    // replaces the button drawable ctor in qbfButton,
    // same args with uiState in place of `this`.
    // runs during litho render (maybe off main): must not throw
    public static Drawable drawable(Object uiState, ImageView.ScaleType _scaleType, Object _modifier,
            Integer _pressedTint, int iconRes, int color, boolean _z) {
        try {
            Object media = IgMedia.fromUiState(uiState);
            String id = IgMedia.id(media);
            IgCarousel.register(IgMedia.stateFromUiState(uiState), id);
            QbfIconDrawable drawable = InstagramRepository.drawable(id, () -> new QbfIconDrawable(
                    loadDrawable(iconRes), loadDrawable(drawableRes("ic_lens_ring_instagram")),
                    loadDrawable(drawableRes("ic_lens_shield_instagram")), id));
            drawable.setColor(color);
            drawable.setVideoPages(Post.videoPages(media));
            return drawable;
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "Error while building drawable: " + t + ", skipping post.");
            return new ColorDrawable(Color.NONE);
        }
    }

    // rip view from litho clickevent
    static Activity activity(Object event) {
        try {
            for (Field f : event.getClass().getFields())
                if (View.class.isAssignableFrom(f.getType())) {
                    View view = (View) f.get(event);
                    return view == null ? null : Ui.activity(view.getContext());
                }
        } catch (Throwable t) {
            Logging.log(Lvl.Error, "qbf.ig click event activity threw: " + t);
        }
        return null;
    }

    static String verdictLabel(QbfJson.ImageScan result) {
        String pct = Math.round(100 * Math.max(0f, Math.min(1f, result.ai_likelihood))) + "% AI";
        return result.prediction == null || result.prediction.isEmpty() ? pct : result.prediction + " · " + pct;
    }

    static void copyLink(Activity activity, String link) {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("Scan link", link));
            showToast("Copied scan link");
        } catch (Exception e) {
            Logging.log(Lvl.Error, "Failed to copy link -- " + e);
            showToast("Failed to copy link");
        }
    }

    private static void showSheet(Activity activity, String postId) {
        Post entry = InstagramRepository.entry(postId);
        QbfJson.ImageScan result = InstagramRepository.currentResult(postId);
        boolean night = Ui.isNight(activity);
        IgBottomSheet sheet = new IgBottomSheet(activity);

        if (entry == null || result == null) {
            sheet
                    .toggle("globe_outline_28", "Create public link?", "public-link",
                            QbfSettings.Prefs.PublicLink.get())
                    .divider()
                    .option("ic_lens_instagram", "Scan now", (BottomSheet s) -> {
                        boolean publicLink = s.get("public-link", false);
                        QbfSettings.Prefs.PublicLink.put(publicLink);
                        InstagramRepository.checkAI(postId, publicLink);
                    });
        } else {
            if (QbfIconDrawable.isC2pa(result)) {
                sheet.text("hatch_details_credentials", c2paMessage(result), null);
            } else {
                String verdictRaw = verdictLabel(result);
                Spannable verdict = new SpannableString(verdictRaw);
                verdict.setSpan(new StyleSpan(Typeface.BOLD), 0, verdictRaw.length(),
                        Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                verdict.setSpan(new ForegroundColorSpan(QbfIconDrawable.verdictColor(result, night)), 0,
                        verdictRaw.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
                sheet.text("ic_lens_instagram", "Scan result", verdict);
                if (result.confidence != null && !result.confidence.isEmpty())
                    sheet.text("instagram_info_pano_outline_24", "Confidence", result.confidence);
            }
            if (result.version != null && !result.version.isEmpty())
                sheet.text("hatch_card_robot_head_outline_32", "Model used", result.version);

            if (result.dashboard_link != null && !result.dashboard_link.isEmpty())
                sheet.option("instagram_link_pano_outline_24", "Dashboard link", result.dashboard_link,
                        (BottomSheet _s) -> copyLink(activity, result.dashboard_link));
            else
                sheet.option("instagram_arrow_cw_pano_outline_24", "Re-scan for shareable link", () -> {
                    showToast("Re-scanning for shareable link...");
                    InstagramRepository.checkAI(postId, true);
                });

            sheet.divider();
            if (result.heatmap != null && result.heatmap.grid != null) {
                boolean visible = entry.overlayVisible;
                sheet.option(visible ? "instagram_eye_off_pano_outline_24" : "instagram_eye_pano_outline_24",
                        visible ? "Hide overlay" : "Show overlay",
                        () -> InstagramRepository.toggleOverlay(postId));
            } else {
                sheet.text("instagram_eye_off_pano_outline_24", "No detection heatmap was returned", null);
            }
        }
        sheet.show();
    }

    public static Function1<Object, Object> onClick(Object uiState) {
        if (QbfSettings.Prefs.Enable.get()) {
            return event -> {
                try {
                    Post post = Post.fromUiState(uiState);
                    // should never be possible
                    if (Post.videoPages(IgMedia.fromUiState(uiState)).contains(IgCarousel.currentPage(post.id))) {
                        showToast("Video scanning is not supported (yet)");
                        return Unit.INSTANCE;
                    }
                    InstagramRepository.registerData(post);
                    Post entry = InstagramRepository.entry(post.id);
                    if (entry != null && entry.scanning) {
                        showToast("Scan in progress");
                        return Unit.INSTANCE;
                    }

                    Activity activity = activity(event);
                    if (activity == null) {
                        Logging.log(Lvl.Error, "qbf.ig button tapped with no activity, ignoring");
                        return Unit.INSTANCE;
                    }
                    showSheet(activity, post.id);
                } catch (Throwable t) {
                    Logging.log(Lvl.Error, "Error inside IgQbfButton onClick: " + t);
                }
                return Unit.INSTANCE;
            };
        } else {
            return event -> Unit.INSTANCE;
        }
    }
}
