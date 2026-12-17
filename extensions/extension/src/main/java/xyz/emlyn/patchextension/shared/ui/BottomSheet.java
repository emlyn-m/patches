package xyz.emlyn.patchextension.shared.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

@SuppressWarnings("unused")
public abstract class BottomSheet {
    private static final int HANDLE_PAD = 8;
    private static final int ROW_H = 56, ROW_PAD = 16, ICON = 24, ICON_GAP = 16;
    private static final int TEXT_SP = 17;
    private static final float VALUE_MAX_FRACTION = 0.6f; // of the space left after the icon
    private static final int VALUE_MAX_LINES = 2;
    private static final int TOP_GAP = 32;
    private static final int BOTTOM_MIN = 8; // no nav bar inset

    private static final int SHOW_MS = 280, HIDE_MS = 200, SETTLE_MS = 180;
    private static final float DISMISS_FRACTION = 1 / 3f;
    private static final int FLING_DP_S = 1000;

    public static final class Style {
        public String font; // res/font name
        public int background, handle, text, textSecondary, divider, scrim, ripple;
        public int corner, handleW, handleH; // dp
    }

    private enum Kind {
        OPTION, TOGGLE, TEXT, DIVIDER
    }

    private static final class Entry {
        final Kind kind;
        final Drawable icon;
        final String label;
        final Consumer<BottomSheet> action; // OPTION; null makes it TEXT
        final String key; // TOGGLE
        final BiConsumer<BottomSheet, Boolean> onToggle; // TOGGLE, nullable
        final CharSequence value; // OPTION / TEXT, right-hand side, nullable

        Entry(Kind kind, Drawable icon, String label, Consumer<BottomSheet> action,
                String key, BiConsumer<BottomSheet, Boolean> onToggle, CharSequence value) {
            this.kind = kind;
            this.icon = icon;
            this.label = label;
            this.action = action;
            this.key = key;
            this.onToggle = onToggle;
            this.value = value;
        }
    }

    private final Activity activity;
    private final List<Entry> entries = new ArrayList<>();
    // shared scratch space for every callback on this sheet; keys are by convention
    private final Map<String, Object> data = new HashMap<>();
    private Consumer<BottomSheet> onDismiss;
    private Sheet dialog;

    protected BottomSheet(Activity activity) {
        this.activity = activity;
    }

    /** resolved once per show() */
    protected abstract Style style(boolean night);

    /** app-styled switch for toggle rows; called once per toggle per show() */
    protected abstract MaterialSwitch makeSwitch(Activity activity, boolean night);

    // ---- data ----------------------------------------------------------------
    // main thread only. toggles write their state here under their key, so any
    // option / toggle / dismiss callback can read it back with get(key)

    public BottomSheet put(String key, Object value) {
        data.put(key, value);
        return this;
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) data.get(key);
    }

    /** returns def if the key is missing or holds a different type */
    public <T> T get(String key, T def) {
        Object v = data.get(key);
        if (v == null || (def != null && !def.getClass().isInstance(v)))
            return def;
        @SuppressWarnings("unchecked")
        T t = (T) v;
        return t;
    }

    public boolean has(String key) {
        return data.containsKey(key);
    }

    /** live view, not a copy */
    public Map<String, Object> data() {
        return data;
    }

    // ---- entries -------------------------------------------------------------

    public BottomSheet option(String iconName, String label, Runnable action) {
        return option(drawable(activity, iconName), label, action);
    }

    public BottomSheet option(Drawable icon, String label, Runnable action) {
        return option(icon, label, action == null ? null : (Consumer<BottomSheet>) (s) -> action.run());
    }

    /** action gets the sheet, for reading data() inside a fluent chain */
    public BottomSheet option(String iconName, String label, Consumer<BottomSheet> action) {
        return option(drawable(activity, iconName), label, action);
    }

    public BottomSheet option(Drawable icon, String label, Consumer<BottomSheet> action) {
        return option(icon, label, null, action);
    }

    /**
     * value (nullable) shows on the right in secondary text. a null action makes
     * the row static: no ripple, not clickable, doesn't close the sheet
     */
    public BottomSheet option(String iconName, String label, CharSequence value, Consumer<BottomSheet> action) {
        return option(drawable(activity, iconName), label, value, action);
    }

    public BottomSheet option(Drawable icon, String label, CharSequence value, Consumer<BottomSheet> action) {
        entries.add(new Entry(action == null ? Kind.TEXT : Kind.OPTION, icon, label, action, null, null, value));
        return this;
    }

    /**
     * a switch row; doesn't close the sheet. state lives in data under key (as a
     * Boolean): if the key is already set that wins over initial, so put() before
     * show() also works
     */
    public BottomSheet toggle(String iconName, String label, String key, boolean initial) {
        return toggle(drawable(activity, iconName), label, key, initial, null);
    }

    public BottomSheet toggle(String iconName, String label, String key, boolean initial,
            BiConsumer<BottomSheet, Boolean> onToggle) {
        return toggle(drawable(activity, iconName), label, key, initial, onToggle);
    }

    public BottomSheet toggle(Drawable icon, String label, String key, boolean initial,
            BiConsumer<BottomSheet, Boolean> onToggle) {
        if (key == null)
            throw new IllegalArgumentException("toggle needs a key");
        if (!(data.get(key) instanceof Boolean))
            data.put(key, initial);
        entries.add(new Entry(Kind.TOGGLE, icon, label, null, key, onToggle, null));
        return this;
    }

    /** static, non-clickable row: icon, label on the left, value on the right */
    public BottomSheet text(String iconName, String label, CharSequence value) {
        return text(drawable(activity, iconName), label, value);
    }

    public BottomSheet text(Drawable icon, String label, CharSequence value) {
        return option(icon, label, value, null);
    }

    public BottomSheet divider() {
        entries.add(new Entry(Kind.DIVIDER, null, null, null, null, null, null));
        return this;
    }

    /** runs on all closures, after any option action */
    public BottomSheet onDismiss(Runnable onDismiss) {
        return onDismiss(onDismiss == null ? null : (Consumer<BottomSheet>) (s) -> onDismiss.run());
    }

    public BottomSheet onDismiss(Consumer<BottomSheet> onDismiss) {
        this.onDismiss = onDismiss;
        return this;
    }

    public void show() {
        if (dialog != null || activity.isFinishing())
            return;
        dialog = new Sheet();
        dialog.show();
    }

    public void dismiss() {
        if (dialog != null)
            dialog.animateOut(null);
    }

    private boolean night() {
        return Ui.isNight(activity);
    }

    private int dp(float v) {
        return Ui.dp(activity, v);
    }

    private static Drawable drawable(Context ctx, String name) {
        if (name == null)
            return null;
        int id = ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
        return id == 0 ? null : ctx.getDrawable(id);
    }

    private static Typeface font(Context ctx, String name) {
        int id = ctx.getResources().getIdentifier(name, "font", ctx.getPackageName());
        if (id == 0 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O)
            return null;
        try {
            return ctx.getResources().getFont(id);
        } catch (Exception e) {
            return null;
        }
    }

    private final class Sheet extends Dialog {
        private final Style style = style(night());
        private final FrameLayout root;
        private final View scrim;
        private final SheetLayout sheet;
        private final ScrollView scroll;
        private boolean closing;
        private int topInset;

        @SuppressWarnings("deprecation")
        Sheet() {
            super(activity, android.R.style.Theme_Translucent_NoTitleBar);
            root = new FrameLayout(activity);

            scrim = new View(activity);
            scrim.setBackgroundColor(style.scrim);
            scrim.setOnClickListener((v) -> animateOut(null));
            root.addView(scrim, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            sheet = new SheetLayout(activity);
            sheet.setOrientation(LinearLayout.VERTICAL);
            sheet.setClickable(true);
            float r = dp(style.corner);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(style.background);
            bg.setCornerRadii(new float[] { r, r, r, r, 0, 0, 0, 0 });
            sheet.setBackground(bg);
            sheet.setClipToOutline(true);

            View handle = new View(activity);
            GradientDrawable handleBg = new GradientDrawable();
            handleBg.setColor(style.handle);
            handleBg.setCornerRadius(dp(style.handleH) / 2f);
            handle.setBackground(handleBg);
            LinearLayout.LayoutParams handleParams = new LinearLayout.LayoutParams(
                    dp(style.handleW), dp(style.handleH));
            handleParams.gravity = Gravity.CENTER_HORIZONTAL;
            handleParams.setMargins(0, dp(HANDLE_PAD), 0, dp(HANDLE_PAD));
            sheet.addView(handle, handleParams);

            LinearLayout list = new LinearLayout(activity);
            list.setOrientation(LinearLayout.VERTICAL);
            for (Entry e : entries)
                list.addView(e.kind == Kind.DIVIDER ? dividerView() : row(e));

            scroll = new ScrollView(activity);
            scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
            scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(list);
            sheet.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sheetParams.gravity = Gravity.BOTTOM;
            root.addView(sheet, sheetParams);

            root.setOnApplyWindowInsetsListener((v, insets) -> {
                int top, bottom, left, right;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets i = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    top = i.top;
                    bottom = i.bottom;
                    left = i.left;
                    right = i.right;
                } else {
                    top = insets.getSystemWindowInsetTop();
                    bottom = insets.getSystemWindowInsetBottom();
                    left = insets.getSystemWindowInsetLeft();
                    right = insets.getSystemWindowInsetRight();
                }
                topInset = top;
                FrameLayout.LayoutParams p = (FrameLayout.LayoutParams) sheet.getLayoutParams();
                p.leftMargin = left;
                p.rightMargin = right;
                sheet.setLayoutParams(p);
                sheet.setPadding(0, 0, 0, Math.max(bottom, dp(BOTTOM_MIN)));
                return insets;
            });

            setContentView(root);
            setupWindow();
            setOnDismissListener((d) -> dialog = null);
        }

        @SuppressWarnings("deprecation")
        private void setupWindow() {
            Window w = getWindow();
            if (w == null)
                return;
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.setWindowAnimations(0); // we animate ourselves
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(0);
            w.setNavigationBarColor(0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                w.setNavigationBarContrastEnforced(false);

            boolean lightStatus = false;
            Window aw = activity.getWindow();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController ac = aw.getInsetsController();
                if (ac != null)
                    lightStatus = (ac.getSystemBarsAppearance()
                            & WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS) != 0;
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                            | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    int on = (lightStatus ? WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0)
                            | (night() ? 0 : WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                    c.setSystemBarsAppearance(on, mask);
                }
            } else {
                lightStatus = (aw.getDecorView().getSystemUiVisibility() & View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) != 0;
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                if (lightStatus)
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                if (!night() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                root.setSystemUiVisibility(flags);
            }
        }

        private View row(Entry e) {
            int fg = style.text;

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(ROW_PAD), 0, dp(ROW_PAD), 0);
            row.setMinimumHeight(dp(ROW_H));
            if (e.kind != Kind.TEXT) {
                row.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(style.ripple),
                        null, new ColorDrawable(0xffffffff)));
                row.setClickable(true);
            }

            ImageView icon = new ImageView(activity);
            if (e.icon != null) {
                Drawable d = e.icon.mutate();
                d.setTint(fg);
                icon.setImageDrawable(d);
            }
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            row.addView(icon, new LinearLayout.LayoutParams(dp(ICON), dp(ICON)));

            TextView label = new TextView(activity);
            label.setText(e.label);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP);
            label.setTextColor(fg);
            label.setIncludeFontPadding(false);
            Typeface tf = font(activity, style.font);
            if (tf != null)
                label.setTypeface(tf);
            label.setPadding(0, dp(12), 0, dp(12)); // breathing room if it wraps
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.setMarginStart(dp(ICON_GAP));
            row.addView(label, labelParams);

            if (e.value != null) {
                // a wrap_content sibling gets measured before the weighted label and would
                // happily take the whole row, so cap it and leave the rest for the label
                TextView value = new TextView(activity) {
                    @Override
                    protected void onMeasure(int widthSpec, int heightSpec) {
                        if (MeasureSpec.getMode(widthSpec) != MeasureSpec.UNSPECIFIED) {
                            int cap = Math.round(MeasureSpec.getSize(widthSpec) * VALUE_MAX_FRACTION);
                            widthSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST);
                        }
                        super.onMeasure(widthSpec, heightSpec);
                    }
                };
                value.setText(e.value);
                value.setMaxLines(VALUE_MAX_LINES);
                value.setEllipsize(TextUtils.TruncateAt.END);
                value.setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP);
                value.setTextColor(style.textSecondary);
                value.setIncludeFontPadding(false);
                value.setGravity(Gravity.END);
                if (tf != null)
                    value.setTypeface(tf);
                value.setPadding(0, dp(12), 0, dp(12));
                LinearLayout.LayoutParams valueParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                valueParams.setMarginStart(dp(ICON_GAP));
                row.addView(value, valueParams);
            }

            if (e.kind == Kind.TEXT) {
                row.setFocusable(true); // read label + value as one unit
            } else if (e.kind == Kind.TOGGLE) {
                MaterialSwitch sw = makeSwitch(activity, night());
                sw.setChecked(Boolean.TRUE.equals(data.get(e.key)));
                sw.setOnToggle((checked) -> {
                    data.put(e.key, checked);
                    if (e.onToggle != null)
                        e.onToggle.accept(BottomSheet.this, checked);
                });
                sw.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO); // row speaks for it
                LinearLayout.LayoutParams swParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                swParams.setMarginStart(dp(ICON_GAP));
                row.addView(sw, swParams);
                row.setOnClickListener((v) -> {
                    sw.toggle();
                    describeState(row, sw.isChecked());
                });
                describeState(row, sw.isChecked());
            } else {
                row.setOnClickListener((v) -> animateOut(() -> e.action.accept(BottomSheet.this)));
            }

            return row;
        }

        private void describeState(View row, boolean on) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
                row.setStateDescription(on ? "On" : "Off");
        }

        private View dividerView() {
            View d = new View(activity);
            d.setBackgroundColor(style.divider);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(0.75f)));
            p.setMarginStart(dp(ROW_PAD));
            p.setMarginEnd(dp(ROW_PAD));
            d.setLayoutParams(p);
            return d;
        }

        @Override
        public void show() {
            super.show();
            scrim.setAlpha(0);
            sheet.setVisibility(View.INVISIBLE);
            sheet.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    sheet.getViewTreeObserver().removeOnPreDrawListener(this);
                    sheet.setTranslationY(sheet.getHeight());
                    sheet.setVisibility(View.VISIBLE);
                    settle(0, SHOW_MS, new DecelerateInterpolator(2f), null);
                    return false;
                }
            });
        }

        @Override
        public void cancel() {
            animateOut(null);
        }

        private void settle(float to, int ms, android.animation.TimeInterpolator interp, Runnable end) {
            sheet.animate().cancel();
            sheet.animate()
                    .translationY(to)
                    .setDuration(ms)
                    .setInterpolator(interp)
                    .setUpdateListener((a) -> syncScrim())
                    .setListener(new AnimatorListenerAdapter() {
                        private boolean cancelled;

                        @Override
                        public void onAnimationCancel(Animator animation) {
                            cancelled = true;
                        }

                        @Override
                        public void onAnimationEnd(Animator animation) {
                            if (!cancelled && end != null)
                                end.run();
                        }
                    })
                    .start();
        }

        private void syncScrim() {
            int h = sheet.getHeight();
            scrim.setAlpha(h == 0 ? 1 : 1 - Math.min(1, Math.max(0, sheet.getTranslationY() / h)));
        }

        void animateOut(Runnable then) {
            if (closing)
                return;
            closing = true;
            sheet.setEnabled(false);
            float remaining = sheet.getHeight() - sheet.getTranslationY();
            int ms = Math.max(80, Math.round(HIDE_MS * remaining / Math.max(1, sheet.getHeight())));
            settle(sheet.getHeight(), ms, new AccelerateInterpolator(1.5f), () -> {
                try {
                    dismiss();
                } catch (IllegalArgumentException ignored) {
                }
                if (then != null)
                    then.run();
                if (onDismiss != null)
                    onDismiss.accept(BottomSheet.this);
            });
        }

        private final class SheetLayout extends LinearLayout {
            private final int slop;
            private VelocityTracker velocity;
            private float downY;
            private boolean dragging;

            SheetLayout(Context ctx) {
                super(ctx);
                slop = ViewConfiguration.get(ctx).getScaledTouchSlop();
            }

            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int size = MeasureSpec.getSize(heightSpec);
                if (MeasureSpec.getMode(heightSpec) != MeasureSpec.UNSPECIFIED) {
                    int cap = Math.max(0, size - topInset - dp(TOP_GAP));
                    heightSpec = MeasureSpec.makeMeasureSpec(cap, MeasureSpec.AT_MOST);
                }
                super.onMeasure(widthSpec, heightSpec);
            }

            @Override
            public boolean onInterceptTouchEvent(MotionEvent ev) {
                if (closing)
                    return true;
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        begin(ev);
                        break;
                    case MotionEvent.ACTION_MOVE:
                        track(ev);
                        // only steal downward drags, and only once the list can't scroll up further
                        if (!dragging && ev.getRawY() - downY > slop && !scroll.canScrollVertically(-1))
                            startDrag(ev);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        reset();
                        break;
                }
                return dragging;
            }

            @Override
            public boolean onTouchEvent(MotionEvent ev) {
                if (closing)
                    return true;
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        begin(ev);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        track(ev);
                        if (!dragging && ev.getRawY() - downY > slop)
                            startDrag(ev);
                        if (dragging) {
                            setTranslationY(Math.max(0, ev.getRawY() - downY));
                            syncScrim();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        track(ev);
                        if (dragging) {
                            velocity.computeCurrentVelocity(1000);
                            float vy = velocity.getYVelocity();
                            if (getTranslationY() > getHeight() * DISMISS_FRACTION || vy > dp(FLING_DP_S))
                                animateOut(null);
                            else
                                settle(0, SETTLE_MS, new DecelerateInterpolator(), null);
                        } else {
                            performClick();
                        }
                        reset();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        if (dragging)
                            settle(0, SETTLE_MS, new DecelerateInterpolator(), null);
                        reset();
                        return true;
                }
                return super.onTouchEvent(ev);
            }

            @Override
            public boolean performClick() {
                return super.performClick(); // no-op click target for a11y
            }

            private void begin(MotionEvent ev) {
                downY = ev.getRawY();
                dragging = false;
                if (velocity != null)
                    velocity.recycle();
                velocity = VelocityTracker.obtain();
                track(ev);
            }

            private void track(MotionEvent ev) {
                if (velocity == null)
                    return;
                MotionEvent raw = MotionEvent.obtain(ev);
                raw.setLocation(ev.getRawX(), ev.getRawY());
                velocity.addMovement(raw);
                raw.recycle();
            }

            private void startDrag(MotionEvent ev) {
                dragging = true;
                animate().cancel();
                downY = ev.getRawY() - getTranslationY();
            }

            private void reset() {
                dragging = false;
                if (velocity != null) {
                    velocity.recycle();
                    velocity = null;
                }
            }
        }
    }
}
