CREATE TABLE music_record (
    id INTEGER PRIMARY KEY,
    title TEXT,
    creator_nickname TEXT,
    duration INTEGER
);

CREATE SEQUENCE music_record_id_seq
    INCREMENT BY 1
    START WITH 1;

CREATE INDEX idx_creator_nickname
    ON music_record (creator_nickname);