@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.lazynotes.shared.notes

import kotlinx.cinterop.toKString
import kotlinx.coroutines.runBlocking
import platform.posix.getenv
import platform.posix.unlink
import kotlin.test.Test
import kotlin.uuid.Uuid

/** 通过 hdc 在鸿蒙设备执行。每个场景重开独立的临时文件，不访问应用沙箱里的笔记。 */
class OhosNotesTest {
    private fun verify(scenario: suspend NoteRepositoryContract.() -> Unit) {
        val root = getenv("TMPDIR")?.toKString()?.takeIf { it.startsWith('/') } ?: "/data/local/tmp"
        val path = "$root/lazynotes-${Uuid.random()}.db"
        try {
            runBlocking { NoteRepositoryContract(path) { ohosNotesBuilder(path) }.scenario() }
        } finally {
            for (suffix in listOf("", "-wal", "-shm", "-journal")) unlink(path + suffix)
        }
    }

    @Test
    fun s01Empty() = verify { empty() }

    @Test
    fun s02Offline() = verify { offline() }

    @Test
    fun s03Text() = verify { text() }

    @Test
    fun s05Duplicate() = verify { duplicate() }

    @Test
    fun s08Recovery() = verify { recovery() }
}
