package com.lazynotes.shared.notes

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index

/** 名称可改，关联始终使用稳定 ID；比较键在同一空间内唯一，不同空间允许同名标签。 */
@Entity(
    tableName = "tags",
    primaryKeys = ["space_id", "id"],
    indices = [Index(value = ["space_id", "name_key"], unique = true)],
)
internal data class TagEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    val id: String,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "local_rev") val localRev: Long = 1L,
)

/** position 仅用于同条笔记内的显示顺序；复合外键确保笔记与标签必须属于同一空间。 */
@Entity(
    tableName = "note_tags",
    primaryKeys = ["space_id", "note_id", "tag_id"],
    indices = [Index(value = ["space_id", "tag_id", "note_id"])],
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["space_id", "id"],
            childColumns = ["space_id", "note_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TagEntity::class,
            parentColumns = ["space_id", "id"],
            childColumns = ["space_id", "tag_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class NoteTagEntity(
    @ColumnInfo(name = "space_id") val spaceId: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    @ColumnInfo(name = "tag_id") val tagId: String,
    val position: Int,
)
