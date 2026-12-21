package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** 名称可改，关联始终使用稳定 ID。 */
@Entity(tableName = "tags", indices = [Index(value = ["name_key"], unique = true)])
internal data class TagEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
)

/** position 仅用于同条笔记内的显示顺序。 */
@Entity(
    tableName = "note_tags",
    primaryKeys = ["note_id", "tag_id"],
    indices = [Index(value = ["tag_id", "note_id"])],
    foreignKeys = [
        ForeignKey(NoteEntity::class, ["id"], ["note_id"], onDelete = ForeignKey.CASCADE),
        ForeignKey(TagEntity::class, ["id"], ["tag_id"], onDelete = ForeignKey.CASCADE),
    ],
)
internal data class NoteTagEntity(
    @ColumnInfo(name = "note_id") val noteId: String,
    @ColumnInfo(name = "tag_id") val tagId: String,
    val position: Int,
)
