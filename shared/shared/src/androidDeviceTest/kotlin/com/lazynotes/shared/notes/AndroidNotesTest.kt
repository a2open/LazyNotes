package com.lazynotes.shared.notes

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.util.UUID
import kotlin.test.Test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

/** 在真实 Android SQLite 临时文件上执行 S01–S08 仓储契约测试，每个用例独立建库并在结束后清理目录。 */
class AndroidNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) = runTest {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, UUID.randomUUID().toString())
        check(directory.mkdir())
        try {
            val path = File(directory, DATABASE_NAME).absolutePath
            withContext(Dispatchers.Default) {
                NoteRepositoryContract { androidNotesBuilder(context, path) }.scenario()
            }
        } finally {
            check(directory.deleteRecursively())
        }
    }

    @Test fun s01Empty() = verify { empty() }
    @Test fun s02Offline() = verify { offline() }
    @Test fun s03Text() = verify { text() }
    @Test fun s04Order() = verify { order() }
    @Test fun s05Duplicate() = verify { duplicate() }
    @Test fun s06Missing() = verify { missing() }
    @Test fun s07Observe() = verify { observe() }
    @Test fun s08Recovery() = verify { recovery() }
}
