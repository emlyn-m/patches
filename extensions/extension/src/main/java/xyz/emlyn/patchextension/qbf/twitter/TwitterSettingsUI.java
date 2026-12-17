package xyz.emlyn.patchextension.qbf.twitter;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

import android.app.ActionBar;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.PasswordTransformationMethod;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Space;
import android.widget.TextView;
import xyz.emlyn.patchextension.settings.SettingsActivity;
import xyz.emlyn.patchextension.settings.SettingsEntry;
import xyz.emlyn.patchextension.shared.Result;
import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;
import xyz.emlyn.patchextension.shared.ui.MaterialSwitch;

public class TwitterSettingsUI {
    static final String FONT = "chirp_regular_400";
    static final String FONT_SEMIBOLD = "chirp_medium_500";
    static final String FONT_BOLD = "chirp_bold_700";

    static final int HEADER_GAP = 10;

    static TextView text(SettingsActivity ctx, String text, int sp, String font, int color) {
        TextView view = new TextView(ctx);
        view.setText(text);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTypeface(ctx.font(font));
        view.setTextColor(color);
        view.setIncludeFontPadding(false);
        return view;
    }

    // tinted copy of host-app drawable
    static Drawable drawable(SettingsActivity ctx, String name, int tint) {
        int id = ctx.getResources().getIdentifier(name, "drawable", ctx.getPackageName());
        if (id == 0) {
            Logging.log(Lvl.Warning, "qbf settings: drawable " + name + " not found");
            return null;
        }
        Drawable d = ctx.getDrawable(id).mutate();
        d.setTint(tint);
        return d;
    }

    public static void chrome(SettingsActivity ctx) {
        int bg = ctx.color(TwtColor.BACKGROUND, TwtColor.BACKGROUND_NIGHT);
        int fg = ctx.color(TwtColor.TEXT, TwtColor.TEXT_NIGHT);

        ctx.getWindow().setBackgroundDrawable(new ColorDrawable(bg));

        ActionBar actionBar = ctx.getActionBar();
        if (actionBar == null)
            return;
        actionBar.setBackgroundDrawable(new ColorDrawable(bg));
        actionBar.setElevation(0);
        actionBar.setHomeAsUpIndicator(drawable(ctx, "ic_vector_arrow_left", fg));

        SpannableString title = new SpannableString(ctx.getTitle());
        title.setSpan(new AbsoluteSizeSpan(20, true), 0, title.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        title.setSpan(new ForegroundColorSpan(fg), 0, title.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        Typeface bold = ctx.font(FONT_BOLD);
        if (bold != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            title.setSpan(new TypefaceSpan(bold), 0, title.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
        actionBar.setTitle(title);
    }

    public static void groupHeader(SettingsActivity ctx, LinearLayout root, String title) {
        TextView header = text(ctx, title, 12, FONT_BOLD,
                ctx.color(TwtColor.TEXT_SECONDARY, TwtColor.TEXT_SECONDARY_NIGHT));
        header.setPadding(ctx.dp(2), 0, 0, 0);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = ctx.dp(HEADER_GAP) - ctx.dp(16) - ctx.dp(16);
        root.addView(header, p);
    }

    private static final class Row {
        final FrameLayout frame;
        final LinearLayout content;
        final TextView error;

        Row(FrameLayout frame, LinearLayout content, TextView error) {
            this.frame = frame;
            this.content = content;
            this.error = error;
        }
    }

    private static Row row(SettingsActivity ctx, LinearLayout parent) {
        FrameLayout frame = new FrameLayout(ctx);
        LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        frameParams.setMargins(0, ctx.dp(16), 0, ctx.dp(8));
        frame.setLayoutParams(frameParams);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.setMargins(0, ctx.dp(16), 0, 0);
        row.setLayoutParams(rowParams);
        row.setGravity(Gravity.CENTER_VERTICAL);
        frame.addView(row);

        TextView error = text(ctx, "", 10, FONT_BOLD, ctx.color(TwtColor.ERR, TwtColor.ERR_NIGHT));
        FrameLayout.LayoutParams errorParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        errorParams.gravity = Gravity.TOP | Gravity.START;
        errorParams.setMargins(ctx.dp(2), ctx.dp(6), 0, 0);
        error.setLayoutParams(errorParams);
        frame.addView(error);

        parent.addView(frame);
        return new Row(frame, row, error);
    }

    private static LinearLayout entryLabel(SettingsActivity ctx, String label, String desc) {
        LinearLayout wrapper = new LinearLayout(ctx);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        wrapper.addView(text(ctx, label, 14, FONT_SEMIBOLD, ctx.color(TwtColor.TEXT, TwtColor.TEXT_NIGHT)));
        if (desc != null) {
            TextView descView = text(ctx, desc, 12, FONT, ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));
            descView.setPadding(0, ctx.dp(4), 0, 0);
            wrapper.addView(descView);
        }
        return wrapper;
    }

    private static void labelAndSpacer(SettingsActivity ctx, LinearLayout row, String label, String desc) {
        row.addView(entryLabel(ctx, label, desc),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, .4f));
        row.addView(new Space(ctx),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, .2f));
    }

    public static FrameLayout entryBoolean(SettingsActivity ctx, LinearLayout root, String label,
            String desc, SettingsEntry<Boolean> entry, Consumer<Boolean> onUpdate) {
        Row r = row(ctx, root);
        labelAndSpacer(ctx, r.content, label, desc);

        MaterialSwitch entrySwitch = new MaterialSwitch(ctx,
                "mtrl_switch_track", "mtrl_switch_track_decoration",
                "mtrl_switch_thumb_checked", "mtrl_switch_thumb_unchecked",
                ctx.isNight() ? "ThemeOverlay.Material3.Dark" : "ThemeOverlay.Material3.Light");
        int secondary = ctx.color(TwtColor.TEXT_SECONDARY, TwtColor.TEXT_SECONDARY_NIGHT);
        entrySwitch.setTints(ctx.color(TwtColor.ACCENT, TwtColor.ACCENT_NIGHT), secondary,
                ctx.color(TwtColor.BACKGROUND, TwtColor.BACKGROUND_NIGHT), secondary);

        entrySwitch.setChecked(entry.get());
        entrySwitch.setOnToggle((checked) -> {
            entry.put(checked);
            onUpdate.accept(checked);
        });
        r.frame.setOnClickListener((_v) -> entrySwitch.toggle());
        r.content.addView(entrySwitch, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        return r.frame;
    }

    public static FrameLayout entryNav(SettingsActivity ctx, LinearLayout root, String label,
            Supplier<String> desc, Runnable onClick) {
        Row r = row(ctx, root);

        LinearLayout labelWrapper = entryLabel(ctx, label, desc.get());
        r.content.addView(labelWrapper, new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView descView = (TextView) labelWrapper.getChildAt(1);

        ImageView chevron = new ImageView(ctx);
        chevron.setImageDrawable(drawable(ctx, "ic_vector_chevron_right",
                ctx.color(TwtColor.TEXT_SECONDARY, TwtColor.TEXT_SECONDARY_NIGHT)));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.content.addView(chevron, new LinearLayout.LayoutParams(ctx.dp(20), ctx.dp(20)));

        r.frame.setOnClickListener(v -> onClick.run());
        r.frame.getViewTreeObserver().addOnWindowFocusChangeListener(focused -> {
            if (focused && descView != null)
                descView.setText(desc.get());
        });

        return r.frame;
    }

    public static <T> FrameLayout entryText(SettingsActivity ctx, LinearLayout root, String label,
            String desc, String hint, int inputType, SettingsEntry<T> entry,
            Function<String, Result<T, String>> validateNormalize) {
        Row r = row(ctx, root);
        labelAndSpacer(ctx, r.content, label, desc);

        boolean secret = inputType == (InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        EditText entryInput = new EditText(ctx);
        entryInput.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        entryInput.setHint(hint);
        entryInput.setMaxLines(1);
        entryInput.setInputType(inputType);
        entryInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        entryInput.setText(String.valueOf(entry.get()));
        entryInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        entryInput.setTypeface(ctx.font(FONT));
        entryInput.setPadding(ctx.dp(4), ctx.dp(8), ctx.dp(4), ctx.dp(8));
        entryInput.setTextColor(ctx.color(TwtColor.TEXT_SECONDARY, TwtColor.TEXT_SECONDARY_NIGHT));
        entryInput.setHintTextColor(ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));

        entryInput.setOnEditorActionListener((v, actionId, event) -> {
            boolean done = actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                            && event.getAction() == KeyEvent.ACTION_DOWN);
            if (!done)
                return false;
            InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(entryInput.getWindowToken(), 0);
            entryInput.clearFocus();
            return true;
        });
        entryInput.setOnFocusChangeListener((v, focused) -> {
            if (focused) {
                if (secret)
                    entryInput.setTransformationMethod(null);
                entryInput.post(() -> entryInput.setSelection(entryInput.getText().length()));
                return;
            }
            Result<T, String> entryVal = validateNormalize.apply(entryInput.getText().toString());
            if (entryVal.ok) {
                T normed = entryVal.unwrap();
                entryInput.setText(String.valueOf(normed));
                r.error.setText("");
                entry.put(normed);
            } else {
                r.error.setText(entryVal.err());
            }
            if (secret)
                entryInput.setTransformationMethod(PasswordTransformationMethod.getInstance());
        });
        LinearLayout inputWrapper = new LinearLayout(ctx);
        inputWrapper.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        inputWrapper.addView(entryInput, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        r.content.addView(inputWrapper, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, .4f));

        return r.frame;
    }
}
