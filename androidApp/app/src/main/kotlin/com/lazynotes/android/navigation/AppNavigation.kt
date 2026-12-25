package com.lazynotes.android.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.result.LocalResultEventBus
import androidx.navigation3.runtime.result.rememberResultEventBus
import androidx.navigation3.ui.NavDisplay
import com.lazynotes.android.feature.auth.authEntry
import com.lazynotes.android.feature.chatinfo.chatInfoEntry
import com.lazynotes.android.feature.profile.profileEntry
import com.lazynotes.android.feature.profile.profileInfoEntry
import com.lazynotes.android.feature.search.searchEntry
import com.lazynotes.android.feature.settings.accountSecurityEntry
import com.lazynotes.android.feature.settings.settingsEntry
import com.lazynotes.android.feature.tags.tagManagementEntry
import com.lazynotes.android.feature.timeline.TimelineKey
import com.lazynotes.android.feature.timeline.timelineEntry

/**
 * 通用导航器：仅封装与业务无关的栈操作原语，不承载任何业务事件或页面回传逻辑。
 */
internal class AppNavigator(
    private val backStack: NavBackStack<NavKey>,
) {
    /** 压入目标路由。 */
    fun navigate(key: NavKey) {
        backStack.add(key)
    }

    /** 弹出栈顶页面，保留根路由。 */
    fun popBack() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    /** 清空二级页面，直接退回根路由。 */
    fun popToRoot() {
        while (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }
}

/**
 * 应用根导航容器：仅负责组装 Navigation 3 的返回栈、作用域装饰器与各 Feature 路由注册。
 * 业务页面各自的路由键、参数与结果回传由对应 Feature 目录自行维护。
 */
@Composable
internal fun LazyNotesApp() {
    val backStack = rememberNavBackStack(TimelineKey)
    val navigator = remember(backStack) { AppNavigator(backStack) }
    val resultEventBus = rememberResultEventBus()

    CompositionLocalProvider(LocalResultEventBus provides resultEventBus) {
        NavDisplay(
            backStack = backStack,
            onBack = navigator::popBack,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                timelineEntry(navigator)
                profileEntry(navigator)
                profileInfoEntry(navigator)
                settingsEntry(navigator)
                accountSecurityEntry(navigator)
                authEntry(navigator)
                chatInfoEntry(navigator)
                tagManagementEntry(navigator)
                searchEntry(navigator)
            },
        )
    }
}
