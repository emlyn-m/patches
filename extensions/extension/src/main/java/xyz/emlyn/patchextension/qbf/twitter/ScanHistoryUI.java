package xyz.emlyn.patchextension.qbf.twitter;

import android.animation.LayoutTransition;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.Layout;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.text.style.BackgroundColorSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import xyz.emlyn.patchextension.qbf.twitter.text.QbfText;
import xyz.emlyn.patchextension.settings.SettingsActivity;
import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;

final class ScanHistoryUI {
    static final String PAGE = "twt.qbf.history";
    private static final String PAGE_TITLE = "Scan history";
    private static final int PREVIEW_LINES = 3;
    private static final String INTERNAL_DEEPLINK = "com.x.deeplink.EXTRA_INTERNAL_DEEPLINK";
    private static final int TAG_DOC = 0x8ea34add;

    private ScanHistoryUI() {
    }

    static void drawEntry(SettingsActivity ctx, LinearLayout root) {
        TwitterSettingsUI.entryNav(ctx, root, PAGE_TITLE, ScanHistoryUI::countLabel,
                () -> ctx.startActivity(SettingsActivity.pageIntent(ctx, PAGE, PAGE_TITLE)));
    }

    private static String countLabel() {
        int n = ScanHistory.all().size();
        return n == 0 ? "No scans yet" : n == 1 ? "1 scan" : n + " scans";
    }

    static void drawPage(SettingsActivity ctx, LinearLayout root) {
        TwitterSettingsUI.chrome(ctx);

        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutTransition(new LayoutTransition());
        GradientDrawable divider = new GradientDrawable();
        divider.setColor(ctx.color(TwtColor.DIVIDER, TwtColor.DIVIDER_NIGHT));
        divider.setSize(0, Math.max(1, ctx.dp(1) * 3 / 4));
        list.setDividerDrawable(divider);
        list.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);

        LinearLayout searchBar = new LinearLayout(ctx);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable searchBarBg = new GradientDrawable();
        searchBarBg.setColor(ctx.color(TwtColor.AI_UNSCANNED, TwtColor.AI_UNSCANNED_NIGHT));
        searchBarBg.setCornerRadius(ctx.dp(48));
        searchBar.setBackground(searchBarBg);
        searchBar.setPadding(ctx.dp(14), 0, ctx.dp(14), 0);
        LinearLayout.LayoutParams searchBarParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(40));
        searchBarParams.topMargin = ctx.dp(8);
        searchBarParams.bottomMargin = ctx.dp(8);
        root.addView(searchBar, searchBarParams);
        root.addView(list);

        ImageView searchIcon = new ImageView(ctx);
        searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Drawable searchDrawable = TwitterSettingsUI.drawable(ctx, "ic_vector_search",
                ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));
        if (searchDrawable != null)
            searchIcon.setImageDrawable(searchDrawable);
        searchBar.addView(searchIcon, new LinearLayout.LayoutParams(ctx.dp(18), ctx.dp(18)));

        EditText search = new EditText(ctx);
        search.setHint("Search scans");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setHintTextColor(ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));
        search.setTextColor(ctx.color(TwtColor.TEXT, TwtColor.TEXT_NIGHT));
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        search.setTypeface(ctx.font(TwitterSettingsUI.FONT));
        search.setIncludeFontPadding(false);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(0, 0, 0, 0);
        search.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        searchParams.setMarginStart(ctx.dp(10));
        searchBar.addView(search, searchParams);

        ImageView clear = new ImageView(ctx);
        int clearPad = ctx.dp(3);
        clear.setPadding(clearPad, clearPad, clearPad, clearPad);
        clear.setBackground(selectableBackground(ctx));
        clear.setContentDescription("Clear search");
        Drawable clearDrawable = TwitterSettingsUI.drawable(ctx, "ic_vector_close",
                ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));
        if (clearDrawable != null)
            clear.setImageDrawable(clearDrawable);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> search.setText(""));
        searchBar.addView(clear, new LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24)));

        TextView empty = TwitterSettingsUI.text(ctx, "No scans yet", 14, TwitterSettingsUI.FONT,
                ctx.color(TwtColor.HINT, TwtColor.HINT_NIGHT));
        empty.setPadding(ctx.dp(2), ctx.dp(16), 0, ctx.dp(16));
        root.addView(empty);

        Runnable refresh = () -> {
            String text = String.valueOf(search.getText());
            HistoryQuery query = HistoryQuery.parse(text);
            int shown = filterRows(query, list);
            if (clearDrawable != null)
                clear.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
            empty.setText(list.getChildCount() == 0 ? "No scans yet" : "No matching scans");
            empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
        };

        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable s) {
                refresh.run();
            }

            @Override
            public void beforeTextChanged(CharSequence s, int arg1, int arg2, int arg3) {
            }

            @Override
            public void onTextChanged(CharSequence s, int arg1, int arg2, int arg3) {
            }
        });
        search.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId != EditorInfo.IME_ACTION_SEARCH)
                return false;
            InputMethodManager imm = (InputMethodManager) ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
            v.clearFocus();
            return true;
        });

        for (ScanHistory.Entry entry : ScanHistory.all())
            list.addView(row(ctx, list, refresh, entry));
        refresh.run();
    }

    private static int filterRows(HistoryQuery query, LinearLayout rows) {
        int shown = 0;
        for (int i = 0; i < rows.getChildCount(); i++) {
            View row = rows.getChildAt(i);
            boolean match = query.isEmpty() || query.matches((HistoryQuery.Doc) row.getTag(TAG_DOC));
            row.setVisibility(match ? View.VISIBLE : View.GONE);
            if (match)
                shown++;
        }
        return shown;
    }

    private static View row(SettingsActivity ctx, LinearLayout list, Runnable onRemoved, ScanHistory.Entry entry) {
        int secondary = ctx.color(TwtColor.TEXT_SECONDARY, TwtColor.TEXT_SECONDARY_NIGHT);

        LinearLayout row = new LinearLayout(ctx);
        row.setTag(TAG_DOC, HistoryQuery.Doc.of(entry));
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(ctx.dp(2), ctx.dp(TwitterSettingsUI.HEADER_GAP), ctx.dp(2), ctx.dp(12));
        row.setBackground(selectableBackground(ctx));

        Runnable menu = () -> new TwtBottomSheet(ctx)
                .option("ic_vector_link", "Copy scan link", () -> copyLink(ctx, entry))
                .option("ic_vector_outgoing_stroke", "Open post", () -> openPost(ctx, entry))
                .divider()
                .option("ic_vector_trashcan_stroke", "Delete from history", () -> {
                    ScanHistory.delete(entry);
                    list.removeView(row);
                    onRemoved.run();
                })
                .show();
        row.setOnClickListener(v -> copyLink(ctx, entry));
        row.setOnLongClickListener(v -> {
            menu.run();
            return true;
        });

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(header);

        header.addView(chip(ctx, entry));

        TextView date = TwitterSettingsUI.text(ctx,
                DateUtils.formatDateTime(ctx, entry.scannedAt, DateUtils.FORMAT_SHOW_DATE
                        | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH),
                12, TwitterSettingsUI.FONT, secondary);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dateParams.setMarginStart(ctx.dp(8));
        date.setLayoutParams(dateParams);
        header.addView(date);

        ImageView overflow = new ImageView(ctx);
        int pad = ctx.dp(5);
        overflow.setPadding(pad, pad, pad, pad);
        overflow.setBackground(selectableBackground(ctx));
        overflow.setContentDescription("More options");
        Drawable more = TwitterSettingsUI.drawable(ctx, "ic_vector_overflow",
                ctx.color(TwtColor.KEBAB, TwtColor.KEBAB_NIGHT));
        if (more != null)
            overflow.setImageDrawable(more);
        overflow.setOnClickListener(v -> menu.run());
        header.addView(overflow, new LinearLayout.LayoutParams(ctx.dp(26), ctx.dp(26)));

        TextView body = TwitterSettingsUI.text(ctx, "", 14, TwitterSettingsUI.FONT,
                ctx.color(TwtColor.TEXT, TwtColor.TEXT_NIGHT));
        body.setText(highlighted(entry));
        body.setLineSpacing(0, 1.15f);
        body.setMaxLines(PREVIEW_LINES);
        body.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyParams.topMargin = ctx.dp(6);
        row.addView(body, bodyParams);

        // only offered once the preview actually truncates
        TextView toggle = TwitterSettingsUI.text(ctx, "Show more", 14, TwitterSettingsUI.FONT,
                ctx.color(TwtColor.ACCENT, TwtColor.ACCENT_NIGHT));
        toggle.setPadding(0, ctx.dp(4), ctx.dp(16), ctx.dp(2));
        toggle.setVisibility(View.GONE);
        row.addView(toggle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        boolean[] expanded = { false };
        toggle.setOnClickListener(v -> {
            expanded[0] = !expanded[0];
            body.setMaxLines(expanded[0] ? Integer.MAX_VALUE : PREVIEW_LINES);
            body.setEllipsize(expanded[0] ? null : TextUtils.TruncateAt.END);
            toggle.setText(expanded[0] ? "Show less" : "Show more");
        });
        body.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (expanded[0])
                return;
            int vis = truncated(body) ? View.VISIBLE : View.GONE;
            if (toggle.getVisibility() != vis)
                toggle.post(() -> toggle.setVisibility(vis));
        });

        return row;
    }

    private static boolean truncated(TextView tv) {
        Layout layout = tv.getLayout();
        if (layout == null || layout.getLineCount() == 0)
            return false;
        int last = layout.getLineCount() - 1;
        return layout.getEllipsisCount(last) > 0 || layout.getLineEnd(last) < tv.getText().length();
    }

    private static TextView chip(SettingsActivity ctx, ScanHistory.Entry entry) {
        int color = Verdict.color(entry.fractionAi, entry.fractionAiAssisted);
        TextView chip = TwitterSettingsUI.text(ctx,
                Verdict.label(entry.predictionShort, entry.fractionAi, entry.fractionAiAssisted,
                        entry.fractionHuman),
                11, TwitterSettingsUI.FONT_BOLD, Verdict.textColor(color, ctx.isNight()));
        chip.setPadding(ctx.dp(7), ctx.dp(2), ctx.dp(7), ctx.dp(2));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(ctx.dp(12));
        bg.setColor(color);
        chip.setBackground(bg);
        return chip;
    }

    private static CharSequence highlighted(ScanHistory.Entry entry) {
        SpannableString s = new SpannableString(entry.text);
        int len = entry.text.length();
        for (ScanHistory.Window w : entry.windows) {
            int color = QbfText.colorFor(w.label);
            int start = Math.max(0, Math.min(w.start, len));
            int end = Math.max(0, Math.min(w.end, len));
            if (color == TwtColor.NONE || start >= end)
                continue;
            s.setSpan(new BackgroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return s;
    }

    private static Drawable selectableBackground(SettingsActivity ctx) {
        TypedValue tv = new TypedValue();
        ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        return ctx.getDrawable(tv.resourceId);
    }

    private static void copyLink(SettingsActivity ctx, ScanHistory.Entry entry) {
        ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("Scan link", entry.dashboardLink));
        Toast.makeText(ctx, "Copied scan link", Toast.LENGTH_SHORT).show();
    }

    private static void openPost(SettingsActivity ctx, ScanHistory.Entry entry) {
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(entry.postUrl()));
        intent.setPackage(ctx.getPackageName());
        // prevent twt from tl-injecting it
        intent.putExtra(INTERNAL_DEEPLINK, true);
        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Logging.log(Lvl.Warning, "no in-app handler for " + entry.postUrl() + ", falling back");
            try {
                ctx.startActivity(intent.setPackage(null));
            } catch (ActivityNotFoundException e2) {
                Toast.makeText(ctx, "Couldn't open post", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
