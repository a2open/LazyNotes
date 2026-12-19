package com.lazynotes.shared.notes

import android.content.Context
import androidx.room3.Room
import androidx.room3.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun androidNotesBuilder(context: Context, path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(context = context.applicationContext, name = path)

internal suspend fun notesRepository(context: Context): NoteRepository = withContext(Dispatchers.IO) {
    val app = context.applicationContext
    ProcessNotes.get { androidNotesBuilder(app, app.getDatabasePath(DATABASE_NAME).absolutePath) }
}
