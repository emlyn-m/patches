package xyz.emlyn.patchextension.qbf.ig;

import java.text.DateFormat;

import android.animation.LayoutTransition;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import xyz.emlyn.patchextension.qbf.ui.Color;
import xyz.emlyn.patchextension.settings.SettingsActivity;
import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;
import xyz.emlyn.patchextension.shared.ui.BottomSheet;
import xyz.emlyn.patchextension.shared.ui.ColorMath;

final class ScanHistoryUI {
    static final String PAGE = "ig.qbf.history";
    private static final String PAGE_TITLE = "Scan history";
    private static final int TAG_DOC = 0x8ea34ade;
    private static final int FOOTER_LINES = 2;

    private ScanHistoryUI() {
    }

    static void drawEntry(SettingsActivity ctx, LinearLayout root) {
        InstagramSettingsUI.entryNav(ctx, root, PAGE_TITLE, ScanHistoryUI::countLabel,
                () -> ctx.startActivity(SettingsActivity.pageIntent(ctx, PAGE, PAGE_TITLE)));
    }

    private static String countLabel() {
        int n = ScanHistory.all().size();
        return n == 0 ? "No scans yet" : n == 1 ? "1 scan" : n + " scans";
    }

    static void drawPage(SettingsActivity ctx, LinearLayout root) {
        InstagramSettingsUI.chrome(ctx);
        int hint = ctx.color(InstagramSettingsUI.IG_TEXT_SECONDARY, InstagramSettingsUI.IG_TEXT_SECONDARY_NIGHT);

        TileGrid list = new TileGrid(ctx, ctx.dp(2));
        list.setLayoutTransition(new LayoutTransition());

        LinearLayout searchBar = new LinearLayout(ctx);
        searchBar.setOrientation(LinearLayout.HORIZONTAL);
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable searchBarBg = new GradientDrawable();
        searchBarBg.setColor(ctx.color(InstagramSettingsUI.IG_SEARCH_FILL, InstagramSettingsUI.IG_SEARCH_FILL_NIGHT));
        searchBarBg.setCornerRadius(ctx.dp(7));
        searchBar.setBackground(searchBarBg);
        searchBar.setPadding(ctx.dp(10), 0, ctx.dp(10), 0);
        LinearLayout.LayoutParams searchBarParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, ctx.dp(36));
        root.setPadding(root.getPaddingLeft(), ctx.dp(10), root.getPaddingRight(), root.getPaddingBottom());
        searchBarParams.bottomMargin = ctx.dp(8);
        root.addView(searchBar, searchBarParams);
        root.addView(list);

        Drawable searchDrawable = InstagramSettingsUI.drawable(ctx, "instagram_search_pano_outline_24", hint);
        if (searchDrawable != null) {
            ImageView searchIcon = new ImageView(ctx);
            searchIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            searchIcon.setImageDrawable(searchDrawable);
            searchBar.addView(searchIcon, new LinearLayout.LayoutParams(ctx.dp(16), ctx.dp(16)));
        }

        EditText search = new EditText(ctx);
        search.setHint("Search");
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setHintTextColor(hint);
        search.setTextColor(ctx.color(InstagramSettingsUI.IG_TEXT, InstagramSettingsUI.IG_TEXT_NIGHT));
        search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        search.setTypeface(ctx.font(InstagramSettingsUI.FONT));
        search.setIncludeFontPadding(false);
        search.setSingleLine(true);
        search.setBackground(null);
        search.setPadding(0, 0, 0, 0);
        search.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchParams = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        searchParams.setMarginStart(ctx.dp(6));
        searchBar.addView(search, searchParams);

        Drawable clearDrawable = InstagramSettingsUI.drawable(ctx, "instagram_circle_x_pano_outline_24", hint);
        ImageView clear = new ImageView(ctx);
        int clearPad = ctx.dp(3);
        clear.setPadding(clearPad, clearPad, clearPad, clearPad);
        clear.setBackground(InstagramSettingsUI.selectableBackground(ctx));
        clear.setContentDescription("Clear search");
        if (clearDrawable != null)
            clear.setImageDrawable(clearDrawable);
        clear.setVisibility(View.GONE);
        clear.setOnClickListener(v -> search.setText(""));
        searchBar.addView(clear, new LinearLayout.LayoutParams(ctx.dp(24), ctx.dp(24)));

        TextView empty = InstagramSettingsUI.text(ctx, "No scans yet", 14, InstagramSettingsUI.FONT,
                ctx.color(InstagramSettingsUI.IG_TEXT_SECONDARY, InstagramSettingsUI.IG_TEXT_SECONDARY_NIGHT));
        empty.setPadding(0, ctx.dp(16), 0, ctx.dp(16));
        root.addView(empty);

        Runnable refresh = () -> {
            String text = String.valueOf(search.getText());
            int shown = filterRows(HistoryQuery.parse(text), list);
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
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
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

        for (ScanHistory.Entry entry : ScanHistory.all()) {
            View row = row(ctx, list, refresh, entry);
            if (row == null)
                continue;
            row.setTag(TAG_DOC, HistoryQuery.Doc.of(entry));
            list.addView(row);
        }
        refresh.run();
    }

    private static Bitmap dataUriToBitmap(String uri) {
        int comma = uri.indexOf(',');
        if (comma == -1 || !uri.substring(0, comma).endsWith(";base64"))
            return null;
        byte[] bytes;
        try {
            bytes = Base64.decode(uri.substring(comma + 1), Base64.DEFAULT);
        } catch (IllegalArgumentException e) {
            Logging.log(Lvl.Warning, "qbf.ig history: bad thumbnail data uri: " + e);
            return null;
        }
        return bytes.length > 0 ? BitmapFactory.decodeByteArray(bytes, 0, bytes.length) : null;
    }

    private static int verdictColor(ScanHistory.Entry entry) {
        if (entry.isC2pa())
            return Color.AI_AI;
        return Color.verdict_color(entry.aiLikelihood, Color.certainty(entry.confidence));
    }

    private static String verdictLabel(ScanHistory.Entry entry) {
        if (entry.isC2pa())
            return "AI · C2PA";
        return Math.round(100 * ColorMath.clamp01(entry.aiLikelihood)) + "% AI";
    }

    private static View verdictChip(SettingsActivity ctx, ScanHistory.Entry entry) {
        int verdictColor = verdictColor(entry);

        TextView chip = InstagramSettingsUI.text(ctx, verdictLabel(entry), 11,
                InstagramSettingsUI.FONT_BOLD, ColorMath.textOn(verdictColor));
        chip.setSingleLine(true);
        chip.setEllipsize(TextUtils.TruncateAt.END);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(ctx.dp(12));
        bg.setColor(verdictColor);
        chip.setBackground(bg);
        chip.setPadding(ctx.dp(8), ctx.dp(4), ctx.dp(8), ctx.dp(4));

        return chip;
    }

    private static View scrim(SettingsActivity ctx, GradientDrawable.Orientation orientation, int alpha,
            int heightDp, int gravity) {
        View scrim = new View(ctx);
        scrim.setBackground(new GradientDrawable(orientation, new int[] { alpha << 24, 0 }));
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                ctx.dp(heightDp));
        params.gravity = gravity;
        scrim.setLayoutParams(params);
        return scrim;
    }

    private static Drawable circleRipple() {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(0xffffffff);
        return new RippleDrawable(ColorStateList.valueOf(0x40ffffff), null, mask);
    }

    private static void openPost(SettingsActivity ctx, ScanHistory.Entry entry) {
        String url = entry.postUrl();
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        intent.setPackage(ctx.getPackageName());
        try {
            ctx.startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Logging.log(Lvl.Warning, "no in-app handler for " + url + ", falling back");
            try {
                ctx.startActivity(intent.setPackage(null));
            } catch (ActivityNotFoundException e2) {
                IgQbfButton.showToast("Couldn't open post");
            }
        }
    }

    @SuppressWarnings("unused")
    private static View row(SettingsActivity ctx, ViewGroup list, Runnable onRemoved, ScanHistory.Entry entry) {
        Bitmap thumbnailSrc = dataUriToBitmap(entry.thumbnail);
        if (thumbnailSrc == null)
            return null;

        int inset = ctx.dp(8);
        FrameLayout root = new FrameLayout(ctx);
        Runnable menu = () -> {
            BottomSheet sheet = new IgBottomSheet(ctx)
                    .option("instagram_link_pano_outline_24", "Copy scan link",
                            () -> IgQbfButton.copyLink(ctx, entry.dashboardLink));

            sheet.option("ic_open_in_new", "Open post", () -> openPost(ctx, entry));
            sheet.divider()
                    .option("instagram_delete_pano_outline_24", "Delete from history", () -> {
                        ScanHistory.delete(entry);
                        list.removeView(root);
                        onRemoved.run();
                    })
                    .show();
        };

        root.setForeground(InstagramSettingsUI.selectableBackground(ctx));
        root.setOnClickListener((_v) -> {
            IgQbfButton.copyLink(ctx, entry.dashboardLink);
        });
        root.setOnLongClickListener((_v) -> {
            menu.run();
            return true;
        });

        ImageView thumbnail = new ImageView(ctx);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbnail.setImageBitmap(thumbnailSrc);
        root.addView(thumbnail);

        root.addView(scrim(ctx, GradientDrawable.Orientation.TOP_BOTTOM, 0x55, 48, Gravity.TOP));
        root.addView(scrim(ctx, GradientDrawable.Orientation.BOTTOM_TOP, 0x99, 64, Gravity.BOTTOM));

        View chip = verdictChip(ctx, entry);
        FrameLayout.LayoutParams chipParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        chipParams.gravity = Gravity.TOP | Gravity.START;
        chipParams.setMargins(inset, inset, inset, inset);
        chip.setLayoutParams(chipParams);
        root.addView(chip);

        int detailsPad = ctx.dp(6);
        ImageView details = new ImageView(ctx);
        details.setImageDrawable(
                InstagramSettingsUI.drawable(ctx, "instagram_more_vertical_outline_24", 0xffffffff));
        details.setScaleType(ImageView.ScaleType.FIT_CENTER);
        details.setPadding(detailsPad, detailsPad, detailsPad, detailsPad);
        details.setBackground(circleRipple());
        details.setContentDescription("More options");
        details.setOnClickListener((_v) -> menu.run());
        FrameLayout.LayoutParams detailsParams = new FrameLayout.LayoutParams(ctx.dp(36), ctx.dp(36));
        detailsParams.gravity = Gravity.TOP | Gravity.END;
        int detailsMargin = Math.max(0, inset - detailsPad);
        detailsParams.setMargins(detailsMargin, detailsMargin, detailsMargin, detailsMargin);
        details.setLayoutParams(detailsParams);
        root.addView(details);

        TextView footer = InstagramSettingsUI.text(ctx, footerText(entry), 12, InstagramSettingsUI.FONT,
                0xffffffff);
        footer.setShadowLayer(ctx.dp(2), 0, ctx.dp(1) / 2f, 0x80000000);
        footer.setMaxLines(FOOTER_LINES);
        footer.setEllipsize(TextUtils.TruncateAt.END);
        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT);
        footerParams.gravity = Gravity.BOTTOM | Gravity.START;
        footerParams.setMargins(inset, inset, inset, inset);
        footer.setLayoutParams(footerParams);
        root.addView(footer);

        return root;
    }

    // `<date> · <caption (whitespace collapses)>`; time instead of date for today's
    // scans
    private static String footerText(ScanHistory.Entry entry) {
        String date = String.valueOf(DateUtils.formatSameDayTime(entry.scannedAt, System.currentTimeMillis(),
                DateFormat.MEDIUM, DateFormat.SHORT));
        String caption = entry.caption == null ? "" : entry.caption.replaceAll("\\s+", " ").trim();
        return caption.isEmpty() ? date : date + " · " + caption;
    }

    private static int filterRows(HistoryQuery query, ViewGroup rows) {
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

    private static final class TileGrid extends ViewGroup {
        private static final int COLUMNS = 2;
        private final int gap;

        TileGrid(Context ctx, int gap) {
            super(ctx);
            this.gap = gap;
        }

        private int cellSize(int width) {
            int inner = width - getPaddingLeft() - getPaddingRight() - gap * (COLUMNS - 1);
            return Math.max(0, inner / COLUMNS);
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int cell = cellSize(width);
            int cellSpec = MeasureSpec.makeMeasureSpec(cell, MeasureSpec.EXACTLY);
            int shown = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE)
                    continue;
                child.measure(cellSpec, cellSpec);
                shown++;
            }
            int rows = (shown + COLUMNS - 1) / COLUMNS;
            int height = rows == 0 ? 0 : rows * cell + (rows - 1) * gap;
            setMeasuredDimension(width,
                    resolveSize(height + getPaddingTop() + getPaddingBottom(), heightSpec));
        }

        @Override
        protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int cell = cellSize(r - l);
            boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
            int slot = 0;
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (child.getVisibility() == GONE)
                    continue;
                int col = slot % COLUMNS;
                if (rtl)
                    col = COLUMNS - 1 - col;
                int x = getPaddingLeft() + col * (cell + gap);
                int y = getPaddingTop() + (slot / COLUMNS) * (cell + gap);
                child.layout(x, y, x + cell, y + cell);
                slot++;
            }
        }
    }
}
