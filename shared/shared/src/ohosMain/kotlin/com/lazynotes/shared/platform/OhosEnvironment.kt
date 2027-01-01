package com.lazynotes.shared.platform

import org.cpf.kotlin.akinterop.annotation.KNExportFunction
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** 主线程设置持久目录和缓存目录，IO 线程按需读取。只保存路径，不持有宿主上下文。 */
@OptIn(ExperimentalAtomicApi::class)
internal class OhosEnvironment {
    private data class Directories(val filesDir: String, val cacheDir: String)

    private val directories = AtomicReference<Directories?>(null)
    private val bound: Directories
        get() = checkNotNull(directories.load()) { "请先调用 initialize 初始化鸿蒙共享层" }

    val filesDir: String get() = bound.filesDir
    val cacheDir: String get() = bound.cacheDir

    fun initialize(filesDir: String, cacheDir: String) {
        require(listOf(filesDir, cacheDir).all { it.startsWith('/') && it.length > 1 }) {
            "应用目录必须是非根绝对路径"
        }
        // 多个 Ability 共用进程数据库和头像缓存，两条路径一次绑定，不能分别覆盖。
        val next = Directories(filesDir, cacheDir)
        val previous = directories.compareAndExchange(null, next)
        check(previous == null || previous == next) { "进程内不能切换应用目录" }
    }
}

internal val ohosEnvironment = OhosEnvironment()

/** 在主线程创建首个 Store 前传入应用持久目录 [filesDir] 与临时缓存目录 [cacheDir]。同一目录可重复初始化，数据库按需打开。 */
@KNExportFunction
fun initialize(filesDir: String, cacheDir: String) = ohosEnvironment.initialize(filesDir, cacheDir)
