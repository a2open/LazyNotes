package com.lazynotes.shared.notes

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID

/** 每个仓储场景使用独立的 Android 临时库，结束后清理。 */
internal class AndroidNotesTest : NoteRepositoryTest() {
    override suspend fun withRepository(scenario: suspend NoteRepositoryContract.() -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, UUID.randomUUID().toString())
        check(directory.mkdir())
        try {
            val path = File(directory, DATABASE_NAME).absolutePath
            NoteRepositoryContract(path) { androidNotesBuilder(context, path) }.scenario()
        } finally {
            check(directory.deleteRecursively())
        }
    }
}
