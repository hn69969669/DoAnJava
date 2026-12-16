CREATE TABLE filter_rule (
    profile_id BIGINT NOT NULL REFERENCES reader_profile(id),
    rule_type VARCHAR(10) NOT NULL CHECK (rule_type IN ('INCLUDE','EXCLUDE')),
    phrase VARCHAR(120) NOT NULL,
    normalized VARCHAR(120) NOT NULL,
    PRIMARY KEY (profile_id, rule_type, normalized)
);
CREATE TABLE user_item_state (
    profile_id BIGINT NOT NULL REFERENCES reader_profile(id),
    item_id BIGINT NOT NULL REFERENCES content_item(id),
    read_at TIMESTAMP WITH TIME ZONE,
    saved_at TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (profile_id, item_id)
);
CREATE INDEX ix_saved_at ON user_item_state(profile_id,saved_at);
