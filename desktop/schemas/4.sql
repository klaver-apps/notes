CREATE TABLE Attachment (
    kind TEXT NOT NULL,
    name TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    size INTEGER NOT NULL,
    PRIMARY KEY (kind, name)
);

CREATE TABLE DeletedLabel (
    id TEXT NOT NULL PRIMARY KEY,
    value TEXT NOT NULL,
    revision INTEGER NOT NULL,
    deletedTimestamp INTEGER NOT NULL,
    origin TEXT
);

CREATE TABLE DeletedNote (
    id TEXT NOT NULL PRIMARY KEY,
    revision INTEGER NOT NULL,
    deletedTimestamp INTEGER NOT NULL,
    origin TEXT
);

CREATE TABLE Device (
    id TEXT NOT NULL PRIMARY KEY,
    databaseId TEXT,
    receivedRevision INTEGER NOT NULL DEFAULT 0,
    acknowledgedRevision INTEGER NOT NULL DEFAULT 0,
    lastSyncTimestamp INTEGER,
    labelsBase TEXT
, sentRevision INTEGER, seenRevision INTEGER);

CREATE TABLE Label (
    id TEXT NOT NULL PRIMARY KEY,
    value TEXT NOT NULL UNIQUE,
    position INTEGER NOT NULL,
    revision INTEGER NOT NULL,
    origin TEXT
);

CREATE TABLE Note (
    id TEXT NOT NULL PRIMARY KEY,
    folder TEXT NOT NULL,
    hidden INTEGER NOT NULL,
    content TEXT NOT NULL,
    revision INTEGER NOT NULL,
    origin TEXT
);

CREATE TABLE NoteBase (
    device TEXT NOT NULL REFERENCES Device (id) ON DELETE CASCADE,
    noteId TEXT NOT NULL,
    content TEXT NOT NULL,
    PRIMARY KEY (device, noteId)
);

CREATE TABLE PageTextIndex (
    name TEXT NOT NULL,
    page INTEGER NOT NULL,
    text TEXT NOT NULL,
    PRIMARY KEY (name, page)
);

CREATE TABLE PendingAttachment (
    kind TEXT NOT NULL,
    name TEXT NOT NULL,
    sha256 TEXT NOT NULL,
    size INTEGER NOT NULL,
    PRIMARY KEY (kind, name)
);

CREATE TABLE SyncState (
    id INTEGER NOT NULL PRIMARY KEY CHECK (id = 0),
    revision INTEGER NOT NULL,
    databaseId TEXT NOT NULL
);

CREATE INDEX Attachment_sha256 ON Attachment (sha256);

CREATE INDEX DeletedLabel_revision ON DeletedLabel (revision);

CREATE INDEX DeletedNote_revision ON DeletedNote (revision);

CREATE INDEX Label_revision ON Label (revision);

CREATE INDEX Note_folder ON Note (folder, hidden);

CREATE INDEX Note_revision ON Note (revision);
