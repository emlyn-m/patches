package xyz.emlyn.patchextension.qbf.twitter.text;

// stubs: implemented by patch
@SuppressWarnings("unused")
public class TextStubs {
    // twitter html unescape
    public static String htmlUnescape(String raw) {
        throw new UnsupportedOperationException("TextStubs.htmlUnescape not implemented");
    }

    // AdjustedTextEntity.adjustedStartIdx
    public static int entityStart(Object entity) {
        throw new UnsupportedOperationException("TextStubs.entityStart not implemented");
    }

    // AdjustedTextEntity.adjustedEndIdx
    public static int entityEnd(Object entity) {
        throw new UnsupportedOperationException("TextStubs.entityEnd not implemented");
    }

    // AdjustedTextEntity.entity
    public static Object entityModel(Object entity) {
        throw new UnsupportedOperationException("TextStubs.entityModel not implemented");
    }

    // model instanceof UrlEntity
    public static boolean isUrlEntity(Object model) {
        throw new UnsupportedOperationException("TextStubs.isUrlEntity not implemented");
    }

    // UrlEntity.displayUrl
    public static String urlDisplay(Object model) {
        throw new UnsupportedOperationException("TextStubs.urlDisplay not implemented");
    }

    // DisplayTextRange.startIdx (code points)
    public static int rangeStart(Object range) {
        throw new UnsupportedOperationException("TextStubs.rangeStart not implemented");
    }

    // display text for an AdjustedTextEntity if it's a url, else null
    public static String entityDisplayUrl(Object entity) {
        Object model = entityModel(entity);
        return model != null && isUrlEntity(model) ? urlDisplay(model) : null;
    }
}
