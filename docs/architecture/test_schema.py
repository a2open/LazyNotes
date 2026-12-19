"""用 Python 标准库验证设计 SQL。执行 python3 docs/architecture/test_schema.py"""
import sqlite3
import tempfile
import unittest
from pathlib import Path

DDL = Path(__file__).with_name("schema-v1.sql").read_text(encoding="utf-8")
INSERT = "INSERT INTO notes(id, body, created_at_ms, updated_at_ms) VALUES (?, ?, ?, ?)"
EDIT = "UPDATE notes SET body=?, updated_at_ms=? WHERE id=?"
DELETE = "DELETE FROM notes WHERE id=?"
READ = "SELECT id, body, created_at_ms, updated_at_ms FROM notes ORDER BY created_at_ms, local_seq"


class NoteSchemaTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.file = Path(directory.name) / "notes.db"
        self.connect()
        self.db.executescript(DDL)
        with self.db:
            self.db.executemany(INSERT, [
                ("z", "第一行\n第二行", 1000, 1000),
                ("a", "同毫秒后发", 1000, 1000),
                ("b", "稍后", 2000, 2000),
            ])

    def connect(self):
        self.db = sqlite3.connect(self.file)
        self.addCleanup(self.db.close)

    def rows(self):
        return self.db.execute(READ).fetchall()

    def test_stable_order(self):
        self.assertEqual([row[0] for row in self.rows()], ["z", "a", "b"])

    def test_edit_in_place(self):
        self.assertEqual(self.db.execute(EDIT, ("改好", 3000, "z")).rowcount, 1)
        self.assertEqual(self.rows()[0], ("z", "改好", 1000, 3000))

    def test_duplicate_cannot_overwrite(self):
        before = self.rows()
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute(INSERT, ("a", "重复写入", 9000, 9000))
        self.assertEqual(self.rows(), before)

    def test_delete_and_reopen(self):
        with self.db:
            self.assertEqual(self.db.execute(DELETE, ("a",)).rowcount, 1)
            self.assertEqual(self.db.execute(EDIT, ("迟到", 3000, "a")).rowcount, 0)
        self.db.close()
        self.connect()
        self.assertEqual(self.rows(), [("z", "第一行\n第二行", 1000, 1000), ("b", "稍后", 2000, 2000)])

    def test_failed_transaction(self):
        before = self.rows()
        with self.assertRaises(sqlite3.IntegrityError), self.db:
            self.db.execute(DELETE, ("a",))
            self.db.execute(INSERT, ("b", "冲突", 9000, 9000))
        self.assertEqual(self.rows(), before)


if __name__ == "__main__":
    unittest.main(verbosity=2)
