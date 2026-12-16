ALTER TABLE content_item ADD COLUMN feed_time TIMESTAMP WITH TIME ZONE
    GENERATED ALWAYS AS (COALESCE(published_at, first_seen));
CREATE INDEX ix_rss_feed_order ON content_item(feed_time DESC, id DESC);
