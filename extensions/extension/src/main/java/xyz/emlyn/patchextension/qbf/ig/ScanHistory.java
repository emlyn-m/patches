package xyz.emlyn.patchextension.qbf.ig;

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

public final class ScanHistory {
    private static final int VERSION = 1;
    // keep lower than twts
    private static final int MAX_ENTRIES = 100;
    // major axis
    static final int THUMBNAIL_PX = 256;
    private static final String FILE = "xyz.emlyn.patches.instagram.qbf.history.json";

    public static final class Entry {
        public final String postId;
        // shortcode, null for entries recorded before it was stored
        public final String code;
        // carousel page the scan was for
        public final int page;
        public final long scannedAt;
        public final String caption;
        public final String prediction;
        public final float aiLikelihood;
        public final String confidence;
        public final String detectionSource;
        public final String version;
        public final String dashboardLink;
        // jpeg url of original
        public final String thumbnail;

        Entry(String postId, String code, int page, long scannedAt, String caption, String prediction,
                float aiLikelihood,
                String confidence, String detectionSource, String version, String dashboardLink, String thumbnail) {
            this.postId = postId;
            this.code = code;
            this.page = page;
            this.scannedAt = scannedAt;
            this.caption = caption;
            this.prediction = prediction;
            this.aiLikelihood = aiLikelihood;
            this.confidence = confidence;
            this.detectionSource = detectionSource;
            this.version = version;
            this.dashboardLink = dashboardLink;
            this.thumbnail = thumbnail;
        }

        // nullable
        public String postUrl() {
            return code == null || code.isEmpty() ? null : "https://www.instagram.com/p/" + code + "/";
        }

        public boolean isC2pa() {
            return "c2pa".equals(detectionSource);
        }

        JSONObject toJson() throws JSONException {
            return new JSONObject()
                    .put("post_id", postId)
                    .put("code", orNull(code))
                    .put("page", page)
                    .put("scanned_at", scannedAt)
                    .put("caption", caption)
                    .put("prediction", orNull(prediction))
                    .put("ai_likelihood", aiLikelihood)
                    .put("confidence", orNull(confidence))
                    .put("detection_source", orNull(detectionSource))
                    .put("version", orNull(version))
                    .put("dashboard_link", orNull(dashboardLink))
                    .put("thumbnail", thumbnail);
        }

        static Entry fromJson(JSONObject o) throws JSONException {
            return new Entry(
                    o.getString("post_id"),
                    str(o, "code"),
                    o.optInt("page", 0),
                    o.getLong("scanned_at"),
                    o.optString("caption", ""),
                    str(o, "prediction"),
                    (float) o.optDouble("ai_likelihood", 0),
                    str(o, "confidence"),
                    str(o, "detection_source"),
                    str(o, "version"),
                    str(o, "dashboard_link"),
                    str(o, "thumbnail"));
        }

        private static Object orNull(String s) {
            return s == null ? JSONObject.NULL : s;
        }

        private static String str(JSONObject o, String key) {
            return o.isNull(key) ? null : o.optString(key);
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

    public static synchronized void record(String postId, String code, int page, String caption, QbfJson.ImageScan scan,
            String thumbnail) {
        if (!hasLink(scan.dashboard_link))
            return;
        if (thumbnail == null) {
            Logging.log(Lvl.Warning, "no thumbnail for post " + postId + " page " + page + ", not recording");
            return;
        }
        Entry entry = new Entry(postId, code, page, System.currentTimeMillis(), caption == null ? "" : caption,
                scan.prediction, scan.ai_likelihood, scan.confidence, scan.detection_source, scan.version,
                scan.dashboard_link, thumbnail);

        List<Entry> list = load();
        removeByKey(list, postId, page);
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

    private static void removeByKey(List<Entry> list, String postId, int page) {
        for (int i = list.size() - 1; i >= 0; i--) {
            Entry e = list.get(i);
            if (e.page == page && e.postId.equals(postId))
                list.remove(i);
        }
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
                    if (hasLink(e.dashboardLink) && e.thumbnail != null)
                        entries.add(e);
                } catch (JSONException e) {
                    Logging.log(Lvl.Warning, "skipping malformed ig scan history entry " + i + ": " + e);
                }
            }
        } catch (Exception e) {
            Logging.log(Lvl.Error, "failed to load ig scan history: " + e);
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
            Logging.log(Lvl.Error, "failed to serialize ig scan history: " + e);
            return;
        }
        io.execute(() -> {
            AtomicFile f;
            FileOutputStream out = null;
            try {
                f = file();
            } catch (Exception e) {
                Logging.log(Lvl.Error, "failed to open ig scan history: " + e);
                return;
            }
            try {
                out = f.startWrite();
                out.write(json.getBytes(StandardCharsets.UTF_8));
                f.finishWrite(out);
            } catch (Exception e) {
                Logging.log(Lvl.Error, "failed to write ig scan history: " + e);
                if (out != null)
                    f.failWrite(out);
            }
        });
    }
}
