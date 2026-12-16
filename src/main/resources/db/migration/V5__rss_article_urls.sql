CREATE TABLE rss_article_url (
    url_key VARCHAR(64) PRIMARY KEY,
    item_id BIGINT NOT NULL REFERENCES content_item(id) ON DELETE CASCADE
);
CREATE INDEX ix_rss_article_url_item ON rss_article_url(item_id);

INSERT INTO rss_article_url (url_key, item_id)
SELECT identity_key, id FROM content_item WHERE platform = 'NEWS' AND item_type = 'ARTICLE';
