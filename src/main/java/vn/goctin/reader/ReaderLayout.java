package vn.goctin.reader;

/** Controls which feed streams are loaded and rendered for one GET, never what is saved. */
public enum ReaderLayout {
    BOTH("both"), READ("read"), WATCH("watch");

    private final String query;

    ReaderLayout(String query) { this.query = query; }
    public String query() { return query; }
    public boolean showsArticles() { return this != WATCH; }
    public boolean showsVideos() { return this != READ; }

    public static ReaderLayout select(String raw) {
        var explicit = explicitQuery(raw);
        if ("read".equals(explicit)) return READ;
        if ("watch".equals(explicit)) return WATCH;
        return BOTH;
    }

    /** A fixed token may be passed back to an internal route; unknown input is never reflected. */
    public static String explicitQuery(String raw) {
        for (var layout : values()) if (layout.query.equals(raw)) return layout.query;
        return null;
    }
}
