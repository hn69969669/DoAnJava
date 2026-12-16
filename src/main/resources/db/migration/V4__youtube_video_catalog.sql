CREATE TABLE youtube_channel (
    channel_id VARCHAR(24) PRIMARY KEY,
    last_attempt TIMESTAMP WITH TIME ZONE,
    next_attempt TIMESTAMP WITH TIME ZONE,
    status VARCHAR(300) NOT NULL
);
CREATE TABLE youtube_metadata (
    item_id BIGINT PRIMARY KEY REFERENCES content_item(id) ON DELETE CASCADE,
    channel_id VARCHAR(24) NOT NULL REFERENCES youtube_channel(channel_id),
    video_id VARCHAR(11) NOT NULL UNIQUE,
    duration VARCHAR(40),
    verified_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX ix_youtube_channel ON youtube_metadata(channel_id, verified_at);
