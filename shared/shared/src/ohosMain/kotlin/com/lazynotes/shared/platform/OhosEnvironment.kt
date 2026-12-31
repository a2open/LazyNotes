package com.lazynotes.shared.platform

import org.cpf.kotlin.akinterop.annotation.KNExportFunction
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** 主线程设置持久目录，IO 线程按需读取。只保存路径，不持有宿主上下文。 */
@OptIn(ExperimentalAtomicApi::class)
internal class OhosEnvironment {
    private val directory = AtomicReference<String?>(null)

    val filesDir: String
        get() = checkNotNull(directory.load()) { "请先调用 initialize(filesDir) 初始化鸿蒙共享层" }

    fun initialize(filesDir: String) {
        require(filesDir.startsWith('/') && filesDir.length > 1) { "应用持久目录必须是非根绝对路径" }
        // 多个 Ability 共用进程数据库，重复初始化不能覆盖已绑定的目录。
        val previous = directory.compareAndExchange(null, filesDir)
        check(previous == null || previous == filesDir) { "进程内不能切换应用持久目录" }
    }
}

internal val ohosEnvironment = OhosEnvironment()

/** 在主线程创建首个 Store 前传入应用持久目录 [filesDir]。同一目录可重复初始化，数据库按需打开。 */
@KNExportFunction
fun initialize(filesDir: String) = ohosEnvironment.initialize(filesDir)
