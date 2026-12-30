package com.lazynotes.android

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.lazynotes.android.ui.theme.LazyNotesTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SessionNavigationHostTest {
    @get:Rule
    val compose = createComposeRule()

    // 记录实际挂载与释放顺序，避免只断言最终画面而漏掉短暂的游客导航。
    @Test
    fun firstMountUsesRestoredAccountAndSignOutReplacesItWithGuest() {
        val startup = mutableStateOf<Pair<Boolean, String?>>(false to null)
        val events = mutableListOf<String>()
        compose.setContent {
            LazyNotesTheme {
                val (ready, key) = startup.value
                SessionNavigationHost(ready, key) {
                    DisposableEffect(Unit) {
                        events += "open:$key"
                        onDispose { events += "close:$key" }
                    }
                }
            }
        }
        compose.runOnIdle {
            assertEquals(emptyList<String>(), events)
            startup.value = true to "account"
        }
        compose.runOnIdle {
            assertEquals(listOf("open:account"), events)
            startup.value = true to null
        }
        compose.runOnIdle {
            assertEquals(listOf("open:account", "close:account", "open:null"), events)
        }
    }
}
