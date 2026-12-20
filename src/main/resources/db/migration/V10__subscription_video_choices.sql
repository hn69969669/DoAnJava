-- A row with both flags false records a deliberate removal. Never resurrect it during import.
create table subscription_video_choice (
    profile_id bigint not null references reader_profile(id),
    owner_channel varchar(24) not null,
    video_id varchar(11) not null,
    watch_later boolean not null,
    hidden boolean not null,
    primary key (profile_id, owner_channel, video_id)
);
