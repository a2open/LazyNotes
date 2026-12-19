@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask

internal fun iosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

internal suspend fun notesRepository(): NoteRepository = withContext(Dispatchers.IO) {
    ProcessNotes.get {
        // Application Support 存放应用管理的持久数据，首次启动时目录可能尚未创建。
        val files = NSFileManager.defaultManager
        val root = checkNotNull(files.URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )?.path) { "无法获取 Application Support 目录" }
        val directory = "$root/LazyNotes"
        check(files.createDirectoryAtPath(directory, true, null, null)) { "无法创建笔记目录" }
        iosNotesBuilder("$directory/$DATABASE_NAME")
    }
}
