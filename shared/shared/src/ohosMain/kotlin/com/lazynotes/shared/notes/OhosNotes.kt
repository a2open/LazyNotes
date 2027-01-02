package com.lazynotes.shared.notes

import androidx.room3.Room
import androidx.room3.RoomDatabase
import com.lazynotes.shared.account.AccountSession
import com.lazynotes.shared.account.AccountStore
import com.lazynotes.shared.platform.ohosEnvironment
import com.lazynotes.shared.sync.GuestMergeCoordinator
import com.lazynotes.shared.sync.RoomSyncRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext

/** 由宿主传入固定路径，独立文件测试不使用进程单例。 */
internal fun ohosNotesBuilder(path: String): RoomDatabase.Builder<NotesDatabase> =
    Room.databaseBuilder<NotesDatabase>(name = path)

private fun appNotesBuilder() = ohosNotesBuilder("${ohosEnvironment.filesDir}/$DATABASE_NAME")

/** 在 IO 线程为当前账号打开同步仓储，与笔记仓储使用同一进程库。 */
internal suspend fun syncRepository(space: NoteSpace.Account): RoomSyncRepository =
    withContext(Dispatchers.IO) {
        ProcessNotes.syncRepository(space, ::appNotesBuilder)
    }

/** 在 IO 线程基于进程级库创建游客笔记合并协调器。 */
internal suspend fun guestMergeCoordinator(
    session: AccountSession,
): GuestMergeCoordinator = withContext(Dispatchers.IO) {
    ProcessNotes.guestMergeCoordinator(session, ::appNotesBuilder)
}

/** 远端确认注销后只清理目标账号，不能从已切回游客的导航状态推导空间。 */
internal suspend fun clearAccountNotes(userId: String) = withContext(Dispatchers.IO) {
    ProcessNotes.clearAccountSpace(userId, ::appNotesBuilder)
}

/** 在 IO 线程初始化或复用进程数据库，仓储只访问页面创建时指定的空间。 */
internal suspend fun notesRepository(space: NoteSpace): RoomNoteRepository = withContext(Dispatchers.IO) {
    ProcessNotes.notesRepository(space, ::appNotesBuilder)
}

/** 主线程创建页面时固定当前空间，延迟打开和失败重试都不能读取后续会话的数据。 */
internal fun currentNotesSource(accountStore: AccountStore?): suspend () -> RoomNoteRepository {
    val space = accountStore?.state?.value.noteSpace()
    return { notesRepository(space) }
}
