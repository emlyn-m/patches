package xyz.emlyn.patchextension.qbf.twitter;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import android.content.Context;
import android.util.AtomicFile;
import xyz.emlyn.patchextension.qbf.api.QbfJson;
import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;

// successful text scans, newest first, persisted to the app's private files dir
public final class ScanHistory {
    private static final int VERSION = 1;
    private static final int MAX_ENTRIES = 250;
    private static final String FILE = "xyz.emlyn.patches.twitter.qbf.history.json";

    public static final class Window {
        public final int start;
        public final int end;
        public final String label;
        public final String confidence;
        // NaN when the api omits it
        public final float calibratedConfidence;

        Window(int start, int end, String label, String confidence, float calibratedConfidence) {
            this.start = start;
            this.end = end;
            this.label = label;
            this.confidence = confidence;
            this.calibratedConfidence = calibratedConfidence;
        }

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject().put("start", start).put("end", end).put("label", label)
                    .put("confidence", confidence);
            if (!Float.isNaN(calibratedConfidence))
                o.put("calibrated_confidence", calibratedConfidence);
            return o;
        }

        static Window fromJson(JSONObject w) throws JSONException {
            return new Window(w.getInt("start"), w.getInt("end"), w.optString("label"),
                    w.getString("confidence"),
                    (float) w.optDouble("calibrated_confidence", Double.NaN));
        }
    }

    public static final class Entry {
        public final String tweetId;
        public final long scannedAt;
        // text as sent to the api; window indices point into this
        public final String text;
        public final String predictionShort;
        public final float fractionAi;
        public final float fractionAiAssisted;
        public final float fractionHuman;
        public final String dashboardLink;
        public final List<Window> windows;

        Entry(String tweetId, long scannedAt, String text, String predictionShort, float fractionAi,
                float fractionAiAssisted, float fractionHuman, String dashboardLink, List<Window> windows) {
            this.tweetId = tweetId;
            this.scannedAt = scannedAt;
            this.text = text;
            this.predictionShort = predictionShort;
            this.fractionAi = fractionAi;
            this.fractionAiAssisted = fractionAiAssisted;
            this.fractionHuman = fractionHuman;
            this.dashboardLink = dashboardLink;
            this.windows = windows;
        }

        public String postUrl() {
            // resolves without the author's handle
            return "https://x.com/i/status/" + tweetId;
        }

        JSONObject toJson() throws JSONException {
            JSONArray ws = new JSONArray();
            for (Window w : windows)
                ws.put(w.toJson());
            return new JSONObject()
                    .put("tweet_id", tweetId)
                    .put("scanned_at", scannedAt)
                    .put("text", text)
                    .put("prediction_short", predictionShort)
                    .put("fraction_ai", fractionAi)
                    .put("fraction_ai_assisted", fractionAiAssisted)
                    .put("fraction_human", fractionHuman)
                    .put("dashboard_link", dashboardLink == null ? JSONObject.NULL : dashboardLink)
                    .put("windows", ws);
        }

        static Entry fromJson(JSONObject o) throws JSONException {
            List<Window> windows = new ArrayList<>();
            JSONArray ws = o.optJSONArray("windows");
            if (ws != null) {
                for (int i = 0; i < ws.length(); i++) {
                    windows.add(Window.fromJson(ws.getJSONObject(i)));
                }
            }
            return new Entry(
                    o.getString("tweet_id"),
                    o.getLong("scanned_at"),
                    o.getString("text"),
                    o.isNull("prediction_short") ? null : o.optString("prediction_short"),
                    (float) o.optDouble("fraction_ai", 0),
                    (float) o.optDouble("fraction_ai_assisted", 0),
                    (float) o.optDouble("fraction_human", 0),
                    o.isNull("dashboard_link") ? null : o.optString("dashboard_link"),
                    windows);
        }
    }

    // single thread keeps writes in order
    private static final ExecutorService io = Executors.newSingleThreadExecutor();
    private static List<Entry> entries;

    private ScanHistory() {
    }

    public static synchronized List<Entry> all() {
        return Collections.unmodifiableList(new ArrayList<>(load()));
    }

    public static synchronized void record(String tweetId, String text, QbfJson.TextScan scan) {
        // no share link -> ephemeral, not kept
        if (!hasLink(scan.dashboard_link))
            return;
        List<Window> windows = new ArrayList<>();
        if (scan.windows != null) {
            for (QbfJson.TextScan.Window w : scan.windows)
                windows.add(new Window(w.start_index, w.end_index, w.label, w.confidence,
                        w.calibrated_confidence));
        }
        Entry entry = new Entry(tweetId, System.currentTimeMillis(), text, scan.prediction_short,
                scan.fraction_ai, scan.fraction_ai_assisted, scan.fraction_human, scan.dashboard_link, windows);

        List<Entry> list = load();
        // a post can be rescanned after its cached result is evicted; keep only the
        // latest
        removeById(list, tweetId);
        list.add(0, entry);
        while (list.size() > MAX_ENTRIES)
            list.remove(list.size() - 1);
        save(list);
    }

    public static synchronized void delete(Entry entry) {
        List<Entry> list = load();
        if (list.remove(entry))
            save(list);
    }

    private static boolean hasLink(String link) {
        return link != null && !link.isEmpty();
    }

    private static void removeById(List<Entry> list, String tweetId) {
        for (int i = list.size() - 1; i >= 0; i--)
            if (list.get(i).tweetId.equals(tweetId))
                list.remove(i);
    }

    private static AtomicFile file() throws Exception {
        Context ctx = (Context) Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null);
        return new AtomicFile(new File(ctx.getFilesDir(), FILE));
    }

    private static List<Entry> load() {
        if (entries != null)
            return entries;
        entries = new ArrayList<>();
        try {
            AtomicFile f = file();
            if (!f.getBaseFile().exists())
                return entries;
            JSONObject root = new JSONObject(new String(f.readFully(), StandardCharsets.UTF_8));
            JSONArray arr = root.getJSONArray("entries");
            for (int i = 0; i < arr.length(); i++) {
                try {
                    Entry e = Entry.fromJson(arr.getJSONObject(i));
                    if (hasLink(e.dashboardLink))
                        entries.add(e);
                } catch (JSONException e) {
                    Logging.log(Lvl.Warning, "skipping malformed scan history entry " + i + ": " + e);
                }
            }
        } catch (Exception e) {
            Logging.log(Lvl.Error, "failed to load scan history: " + e);
        }
        return entries;
    }

    private static void save(List<Entry> list) {
        String json;
        try {
            JSONArray arr = new JSONArray();
            for (Entry e : list)
                arr.put(e.toJson());
            json = new JSONObject().put("version", VERSION).put("entries", arr).toString();
        } catch (JSONException e) {
            Logging.log(Lvl.Error, "failed to serialize scan history: " + e);
            return;
        }
        io.execute(() -> {
            AtomicFile f;
            FileOutputStream out = null;
            try {
                f = file();
            } catch (Exception e) {
                Logging.log(Lvl.Error, "failed to open scan history: " + e);
                return;
            }
            try {
                out = f.startWrite();
                out.write(json.getBytes(StandardCharsets.UTF_8));
                f.finishWrite(out);
            } catch (Exception e) {
                Logging.log(Lvl.Error, "failed to write scan history: " + e);
                if (out != null)
                    f.failWrite(out);
            }
        });
    }
}
