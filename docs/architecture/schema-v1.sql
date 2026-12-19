-- v0.1 设计验证用。正式实现由 Room Entity 生成结构并导出 schema。
CREATE TABLE notes (
    local_seq INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
    id TEXT NOT NULL,
    body TEXT NOT NULL,
    created_at_ms INTEGER NOT NULL,
    updated_at_ms INTEGER NOT NULL
);
CREATE UNIQUE INDEX index_notes_id ON notes(id);
CREATE INDEX index_notes_created_at_ms_local_seq ON notes(created_at_ms, local_seq);
