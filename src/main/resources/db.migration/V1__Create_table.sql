CREATE TABLE MusicRecords (
    id INTEGER AUTO_INCREMENT PRIMARY KEY,
    title TEXT,
    creator_nickname TEXT,
    duration INTEGER
);

CREATE INDEX idx_creator_nickname
    ON MusicRecords (creator_nickname)

CREATE INDEX idx_title
    ON MusicRecords (title)