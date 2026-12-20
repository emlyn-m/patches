package xyz.emlyn.patchextension.qbf.ig;

import java.util.function.Supplier;

import android.util.Base64;
import xyz.emlyn.patchextension.shared.logging.Logging;
import xyz.emlyn.patchextension.shared.logging.Lvl;
import xyz.emlyn.patchextension.shared.Lru;
import xyz.emlyn.patchextension.qbf.api.QbfJson;
import xyz.emlyn.patchextension.qbf.api.QbfNet;
import xyz.emlyn.patchextension.shared.Result;
import xyz.emlyn.patchextension.shared.Threads;

public class InstagramRepository {
    public static final int MAX_ENTRIES = 100;
    public static final int MAX_DRAWABLE_ENTRIES = 20;

    private static final Lru<String, Post> ids = new Lru<>(MAX_ENTRIES, null);
    // Post.imageKey -> post id
    private static final Lru<String, String> images = new Lru<>(MAX_ENTRIES * 100, null);
    private static final Lru<String, QbfIconDrawable> drawables = new Lru<>(MAX_DRAWABLE_ENTRIES, null);

    public static synchronized QbfIconDrawable drawable(String id, Supplier<QbfIconDrawable> create) {
        QbfIconDrawable drawable = drawables.get(id);
        if (drawable == null) {
            drawable = create.get();
            drawables.put(id, drawable);
        }
        return drawable;
    }

    static void redraw(String id) {
        Threads.main(() -> {
            QbfIconDrawable drawable;
            synchronized (InstagramRepository.class) {
                drawable = drawables.get(id);
            }
            if (drawable != null)
                drawable.invalidateSelf();
            IgOverlay.redraw(id);
        });
    }

    public static synchronized boolean registerData(Post post) {
        Post entry = ids.get(post.id);
        // merge if not loaded yet
        if (entry == null || post.imagePages.size() > entry.imagePages.size()) {
            if (entry != null) {
                post.results = entry.results;
                post.errors = entry.errors;
                post.scanning = entry.scanning;
                post.overlayVisible = entry.overlayVisible;
            }
            ids.put(post.id, post);
            for (String key : post.imagePages.keySet())
                images.put(key, post.id);
            redraw(post.id);
        }

        int page = IgCarousel.currentPage(post.id);

        return ((entry != null) && (entry.results.containsKey(page)));
    }

    public static synchronized Post entry(String id) {
        Post entry = ids.get(id);
        return entry;
    }

    public static synchronized QbfJson.ImageScan currentResult(String id) {
        Post entry = ids.get(id);
        return entry == null ? null : entry.results.get(IgCarousel.currentPage(id));
    }

    public static synchronized Post postForImage(String key) {
        String postId = images.get(key);
        return postId == null ? null : ids.get(postId);
    }

    public static synchronized void checkAI(String id, boolean publicLink) {
        Post entry = ids.get(id);
        if (entry == null) {
            Logging.log(Lvl.Error, "No data loaded for post " + id);
            IgQbfButton.showToast("No post data to scan. Try reloading the post if possible.");
            return;
        }
        int scanPage = IgCarousel.currentPage(entry.id);
        if (entry.scanning) {
            Logging.log(Lvl.Debug, "Already scanning post " + entry.id);
            return;
        }

        String apiKey = QbfSettings.Prefs.ApiKey.get();
        if (apiKey == null || apiKey.length() == 0) {
            Logging.log(Lvl.Error, "Failed to get api key");
            Threads.main(() -> IgQbfButton.showToast("No API key configured - update it in your app settings."));
            return;
        }

        String apiUrl = QbfSettings.Prefs.DefaultApis.get() ? QbfSettings.Prefs.ApiUrlImage.defaultValue()
                : QbfSettings.Prefs.ApiUrlImage.get();
        if (apiUrl == null || apiUrl.length() == 0) {
            Logging.log(Lvl.Error, "Failed to get image API url.");
            Threads.main(() -> IgQbfButton.showToast("No image API configured - update it in your app settings."));
            return;
        }

        String model = QbfSettings.Prefs.DefaultModels.get() ? QbfSettings.Prefs.ModelImage.defaultValue()
                : QbfSettings.Prefs.ModelImage.get();
        if (model == null || model.length() == 0) {
            Logging.log(Lvl.Error, "Failed to get image model.");
            Threads.main(() -> IgQbfButton.showToast("No Image model configured - update it in your app settings."));
            return;
        }

        // rescans keep the old result if they fail
        boolean rescan = entry.results.containsKey(scanPage);

        String scanId = entry.id;
        String scanCode = entry.code;
        String scanCaption = entry.caption;
        Object imageUrl = IgOverlay.imageUrlFor(scanId, scanPage);
        if (imageUrl == null) {
            Logging.log(Lvl.Error, "No view showing page " + scanPage + " of post " + scanId);
            IgQbfButton.showToast("Failed to load image for page " + (scanPage + 1));
            return;
        }
        int urlWidth = IgMedia.imageWidth(imageUrl);
        int urlHeight = IgMedia.imageHeight(imageUrl);
        entry.scanning = true;
        entry.errors.remove(scanPage);
        redraw(scanId);

        Threads.bg(() -> {
            QbfJson.ImageScan scan = null;
            String thumbnail = null;
            String error = null;
            try {
                CachedImage image = CachedImage.awaitFull(imageUrl);
                if (image == null) {
                    Logging.log(Lvl.Warning, "Timed out waiting for page " + scanPage + " of post " + scanId);
                    error = "Image hasn't finished loading.";
                    Threads.main(() -> IgQbfButton.showToast("Image hasn't finished loading."));
                } else if (!sameAspect(image.width, image.height, urlWidth, urlHeight)) {
                    Logging.log(Lvl.Error, "Cached image " + image.width + "x" + image.height + " doesn't match url "
                            + urlWidth + "x" + urlHeight + ", not scanning");
                    error = "Unable to read post image.";
                    Threads.main(() -> IgQbfButton.showToast("Unable to read post image."));
                } else {
                    Logging.log(Lvl.Debug, "Scanning post " + scanId + " page " + scanPage + ": " + image.width + "x"
                            + image.height + " " + image.mimeType + ", " + image.bytes.length + "B");
                    String payload = Base64.encodeToString(image.bytes, Base64.NO_WRAP);
                    Result<QbfJson.ImageScan, String> scanResult = QbfNet.checkImage(apiKey, apiUrl, model, payload,
                            publicLink);
                    scan = scanResult.unwrapOr(null);
                    if (scan != null)
                        thumbnail = image.thumbnailDataUrl(ScanHistory.THUMBNAIL_PX);
                    if (scan == null) {
                        Logging.log(Lvl.Error, "Error in image scan: " + scanResult.err());
                        error = scanResult.err();
                        String errPost = error;
                        Threads.main(() -> IgQbfButton.showToast(errPost));
                    }
                }
            } catch (Throwable t) {
                Logging.log(Lvl.Error, "Image scan threw: " + t);
                error = String.valueOf(t);
                Threads.main(() -> IgQbfButton.showToast("An unknown error occured while scanning."));
            }

            synchronized (InstagramRepository.class) {
                Post updateEntry = ids.get(scanId);
                if (updateEntry != null) {
                    if (scan != null)
                        updateEntry.results.put(scanPage, scan);
                    else if (!rescan)
                        updateEntry.errors.put(scanPage, error);
                    updateEntry.scanning = false;
                } else {
                    Logging.log(Lvl.Warning, "Discarding result for post " + scanId + ", evicted");
                }
            }

            if (scan != null)
                ScanHistory.record(scanId, scanCode, scanPage, scanCaption, scan, thumbnail);

            redraw(scanId);
        });
    }

    private static boolean sameAspect(int w, int h, int otherW, int otherH) {
        if (w <= 0 || h <= 0 || otherW <= 0 || otherH <= 0)
            return false;
        return Math.abs((float) w / h - (float) otherW / otherH) < 0.01f;
    }

    public static synchronized void toggleOverlay(String id) {
        Post entry = ids.get(id);
        int page = IgCarousel.currentPage(id);
        if (entry == null || !entry.results.containsKey(page)) {
            // entry/result evicted since the click listener checked it - scan instead
            Logging.log(Lvl.Warning,
                    "No result for post " + id + " (page " + page + ") when toggling overlay, scanning instead.");
            checkAI(id, QbfSettings.Prefs.PublicLink.get());
            return;
        }
        QbfJson.ImageScan result = entry.results.get(page);
        if (result.heatmap == null || result.heatmap.grid == null) {
            IgQbfButton.showToast("API did not return a heatmap");
            return;
        }
        entry.overlayVisible = !entry.overlayVisible;
        redraw(id);
    }
}
