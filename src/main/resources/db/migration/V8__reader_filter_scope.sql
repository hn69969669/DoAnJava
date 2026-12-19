-- No row means RSS only: saved filters from before V8 must not hide subscribed videos.
CREATE TABLE reader_filter_scope (
    profile_id BIGINT PRIMARY KEY REFERENCES reader_profile(id),
    scope VARCHAR(7) NOT NULL CHECK (scope IN ('RSS', 'YOUTUBE', 'BOTH'))
);
