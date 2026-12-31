package com.lazynotes.shared.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** 使用独立配置验证目录绑定，避免污染测试进程或访问真实数据库。 */
class OhosEnvironmentTest {
    @Test
    fun rejectsInvalidDirectoriesBeforeBinding() {
        val environment = OhosEnvironment()
        for (path in listOf("", "/", "relative")) {
            assertFailsWith<IllegalArgumentException> { environment.initialize(path) }
        }
        assertFailsWith<IllegalStateException> { environment.filesDir }
        environment.initialize("/sandbox")
        assertEquals("/sandbox", environment.filesDir)
    }

    @Test
    fun repeatedInitializationKeepsTheOriginalDirectory() {
        val environment = OhosEnvironment()
        environment.initialize("/sandbox")
        environment.initialize("/sandbox")
        assertFailsWith<IllegalStateException> { environment.initialize("/other") }
        assertEquals("/sandbox", environment.filesDir)
    }
}
