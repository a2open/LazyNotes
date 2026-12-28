package com.lazynotes.shared.account

/** 每个测试独占的内存凭据存储，可模拟读写失败和写入期间退出登录。 */
internal class MemoryVault : SessionVault {
    var value: String? = null
    var locked = false
    var writeFails = false
    var clearFails = false
    var beforeWrite: () -> Unit = {}

    override fun read(): String? {
        check(!locked)
        return value
    }

    override fun write(value: String) {
        beforeWrite()
        check(!writeFails)
        this.value = value
    }

    override fun clear() {
        check(!locked && !clearFails) { "vault locked" }
        value = null
    }
}
