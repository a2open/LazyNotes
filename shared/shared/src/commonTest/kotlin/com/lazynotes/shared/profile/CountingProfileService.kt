package com.lazynotes.shared.profile

/** 在账号的串行调度器上统计资料读取，不改变当前会话的资料。 */
internal class CountingProfileService : ProfileService by SimulatedProfileService {
    var reads = 0
        private set

    override suspend fun fetchProfile(userId: String): RemoteProfile? {
        reads++
        return null
    }
}
